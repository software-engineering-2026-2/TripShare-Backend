package ufcg.software.engineering.trip.share.service;

import static ufcg.software.engineering.trip.share.dto.GenerateItineraryResponse.AlertCode.CONSTRAINT_VIOLATED;
import static ufcg.software.engineering.trip.share.dto.GenerateItineraryResponse.AlertCode.ESTIMATE_PENDING;
import static ufcg.software.engineering.trip.share.dto.GenerateItineraryResponse.AlertCode.NOT_SCHEDULED;
import static ufcg.software.engineering.trip.share.dto.GenerateItineraryResponse.AlertCode.OUTSIDE_DAY_WINDOW;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ufcg.software.engineering.trip.share.config.PlanningProperties;
import ufcg.software.engineering.trip.share.dto.DailyItineraryResponse;
import ufcg.software.engineering.trip.share.dto.GenerateItineraryRequest;
import ufcg.software.engineering.trip.share.dto.GenerateItineraryResponse;
import ufcg.software.engineering.trip.share.dto.GenerateItineraryResponse.Alert;
import ufcg.software.engineering.trip.share.dto.GenerateItineraryResponse.Total;
import ufcg.software.engineering.trip.share.exceptions.ItineraryReplacementException;
import ufcg.software.engineering.trip.share.models.Activity;
import ufcg.software.engineering.trip.share.models.Activity.Details;
import ufcg.software.engineering.trip.share.models.CartItem;
import ufcg.software.engineering.trip.share.models.ItineraryDay;
import ufcg.software.engineering.trip.share.models.Trip;
import ufcg.software.engineering.trip.share.repository.ActivityRepository;
import ufcg.software.engineering.trip.share.repository.CartItemRepository;
import ufcg.software.engineering.trip.share.repository.ItineraryDayRepository;
import ufcg.software.engineering.trip.share.service.SmartItineraryPlanner.Candidate;

@Service
public class SmartItineraryService {
    private final TripService trips;
    private final ItineraryDayRepository days;
    private final ActivityRepository activities;
    private final CartItemRepository cart;
    private final PlanningProperties planning;

    public SmartItineraryService(TripService trips, ItineraryDayRepository days, ActivityRepository activities,
                                 CartItemRepository cart, PlanningProperties planning) {
        this.trips = trips;
        this.days = days;
        this.activities = activities;
        this.cart = cart;
        this.planning = planning;
    }

    @Transactional
    public GenerateItineraryResponse generate(UUID tripId, UUID dayId, GenerateItineraryRequest request,
                                               AuthenticatedUser identity) {
        Trip trip = trips.ownedTripForUpdate(tripId, identity);
        DailyItineraryService.verifyRevision(trip, request.revision());
        if (dayId == null && (request.departureTime() != null || request.returnTime() != null)) {
            throw DailyItineraryService.invalid("Trip generation uses the saved daily windows");
        }
        List<ItineraryDay> scope = dayId == null ? days.findByTripIdOrderByDayAsc(tripId)
                : List.of(days.findByTripIdAndId(tripId, dayId)
                        .orElseThrow(() -> DailyItineraryService.missing("Day not found in this trip")));
        if (dayId != null) {
            DailyItineraryService.validateWindow(departure(scope.get(0), request), returns(scope.get(0), request));
        }

        var existing = activities.findByItineraryDayIdIn(scope.stream().map(ItineraryDay::getId).toList());
        Map<UUID, List<Input>> byDay = new HashMap<>();
        Map<UUID, Input> inputs = new HashMap<>();
        List<Candidate> globals = new ArrayList<>();
        for (CartItem item : cart.findByTripIdWithDayAndPlaceOrderByCreatedAtAscIdAsc(tripId)) {
            UUID assigned = item.getItineraryDay() == null ? null : item.getItineraryDay().getId();
            if (dayId != null && !dayId.equals(assigned)) {
                continue;
            }
            Input input = Input.from(item);
            inputs.put(item.getId(), input);
            if (assigned == null) {
                globals.add(input.candidate());
            } else {
                byDay.computeIfAbsent(assigned, ignored -> new ArrayList<>()).add(input);
            }
        }
        if (inputs.isEmpty()) {
            throw DailyItineraryService.invalid("No cart items to generate");
        }
        if (!globals.isEmpty()) {
            Map<UUID, Integer> counts = new HashMap<>();
            byDay.forEach((id, items) -> counts.put(id, items.size()));
            existing.forEach(activity -> counts.merge(activity.getItineraryDay().getId(), 1, Integer::sum));
            SmartItineraryPlanner.distribute(scope.stream().map(ItineraryDay::getId).toList(), counts, globals)
                    .forEach((id, assigned) -> assigned.forEach(candidate -> byDay
                            .computeIfAbsent(id, ignored -> new ArrayList<>()).add(inputs.get(candidate.id()))));
        }
        List<ItineraryDay> affected = scope.stream().filter(day -> byDay.containsKey(day.getId())).toList();
        var replacedDates = existing.stream().map(Activity::getItineraryDay)
                .filter(day -> byDay.containsKey(day.getId())).map(ItineraryDay::getDay).distinct().sorted().toList();
        if (!replacedDates.isEmpty() && !Boolean.TRUE.equals(request.confirmReplacement())) {
            throw new ItineraryReplacementException(trip.getItineraryRevision(), replacedDates);
        }
        for (Activity activity : existing) {
            List<Input> dayInputs = byDay.get(activity.getItineraryDay().getId());
            if (dayInputs != null) {
                Input input = Input.from(activity);
                inputs.put(activity.getId(), input);
                dayInputs.add(input);
            }
        }

        List<DailyItineraryResponse.Day> result = new ArrayList<>();
        List<Total> totals = new ArrayList<>();
        List<Alert> alerts = new ArrayList<>();
        for (ItineraryDay day : affected) {
            LocalTime departure = departure(day, request);
            LocalTime returns = returns(day, request);
            var plan = SmartItineraryPlanner.plan(byDay.get(day.getId()).stream().map(Input::candidate).toList(),
                    departure, returns, planning.averageSpeedKmh());
            day.changeWindow(departure, returns);
            List<Activity> scheduled = new ArrayList<>();
            for (var slot : plan.scheduled()) {
                Input input = inputs.get(slot.candidate().id());
                var details = input.withEstimate(slot.travelMinutes(), slot.estimatePending());
                Activity activity = input.activity();
                if (activity == null) {
                    activity = Activity.create(day, slot.startsAt(), scheduled.size(), details);
                    cart.delete(input.item());
                } else {
                    activity.schedule(day, slot.startsAt(), scheduled.size(), details);
                }
                scheduled.add(activity);
                if (slot.outsideWindow()) {
                    alerts.add(new Alert(OUTSIDE_DAY_WINDOW, day.getId(), details.name()));
                }
                if (slot.constraintViolated()) {
                    alerts.add(new Alert(CONSTRAINT_VIOLATED, day.getId(), details.name()));
                }
                if (details.estimatePending()) {
                    alerts.add(new Alert(ESTIMATE_PENDING, day.getId(), details.name()));
                }
            }
            for (Candidate unplaced : plan.unscheduled()) {
                Input input = inputs.get(unplaced.id());
                if (input.item() != null) {
                    input.item().assignDay(day);
                } else {
                    cart.save(CartItem.create(trip, day, input.withEstimate(null, false)));
                    activities.delete(input.activity());
                }
                alerts.add(new Alert(NOT_SCHEDULED, day.getId(), input.details().name()));
            }
            var saved = activities.saveAll(scheduled);
            result.add(DailyItineraryService.toDay(day, saved));
            totals.add(new Total(day.getId(), saved.stream().mapToInt(Activity::getDurationMinutes).sum(),
                    saved.stream().map(Activity::getTravelMinutes).filter(minutes -> minutes != null)
                            .mapToInt(Short::intValue).sum(),
                    saved.stream().filter(Activity::isEstimatePending).count()));
        }
        trip.advanceItineraryRevision();
        return new GenerateItineraryResponse(trip.getItineraryRevision(), result, totals, alerts);
    }

    private static LocalTime departure(ItineraryDay day, GenerateItineraryRequest request) {
        return request.departureTime() == null ? day.getDepartureTime() : request.departureTime();
    }

    private static LocalTime returns(ItineraryDay day, GenerateItineraryRequest request) {
        return request.returnTime() == null ? day.getReturnTime() : request.returnTime();
    }

    private record Input(Candidate candidate, Details details, CartItem item, Activity activity) {
        static Input from(CartItem item) {
            return from(item.getId(), new Details(item.getPlace(), item.getName(), item.getDescription(),
                    item.getLatitude(), item.getLongitude(), item.getDurationMinutes(), item.getTravelMinutes(),
                    item.isEstimatePending(), item.getTimeConstraint()), item, null);
        }

        static Input from(Activity activity) {
            return from(activity.getId(), new Details(activity.getPlace(), activity.getName(), activity.getDescription(),
                    activity.getLatitude(), activity.getLongitude(), activity.getDurationMinutes(), activity.getTravelMinutes(),
                    activity.isEstimatePending(), activity.getTimeConstraint()), null, activity);
        }

        private static Input from(UUID id, Details details, CartItem item, Activity activity) {
            var latitude = details.latitude();
            var longitude = details.longitude();
            if (latitude == null && details.place() != null) {
                latitude = details.place().getLatitude();
                longitude = details.place().getLongitude();
            }
            return new Input(new Candidate(id, details.durationMinutes(), details.timeConstraint(), latitude, longitude),
                    details, item, activity);
        }

        Details withEstimate(Short travelMinutes, boolean pending) {
            return new Details(details.place(), details.name(), details.description(), details.latitude(),
                    details.longitude(), details.durationMinutes(), travelMinutes, pending, details.timeConstraint());
        }
    }
}

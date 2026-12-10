package ufcg.software.engineering.trip.share.service;

import static ufcg.software.engineering.trip.share.dto.DailyItineraryResponse.WarningCode.OUTSIDE_DAY_WINDOW;
import static ufcg.software.engineering.trip.share.dto.DailyItineraryResponse.WarningCode.OVERLAP;
import static ufcg.software.engineering.trip.share.exceptions.DailyItineraryException.Reason.INVALID_REQUEST;
import static ufcg.software.engineering.trip.share.exceptions.DailyItineraryException.Reason.RESOURCE_NOT_FOUND;
import static ufcg.software.engineering.trip.share.exceptions.DailyItineraryException.Reason.STALE_REVISION;
import static ufcg.software.engineering.trip.share.exceptions.DailyItineraryException.Reason.WARNINGS;

import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import ufcg.software.engineering.trip.share.dto.DailyItineraryResponse;
import ufcg.software.engineering.trip.share.dto.DailyItineraryResponse.Warning;
import ufcg.software.engineering.trip.share.dto.SaveDailyItineraryRequest;
import ufcg.software.engineering.trip.share.dto.SaveDailyItineraryRequest.Entry;
import ufcg.software.engineering.trip.share.exceptions.DailyItineraryException;
import ufcg.software.engineering.trip.share.models.Activity;
import ufcg.software.engineering.trip.share.models.Activity.Details;
import ufcg.software.engineering.trip.share.models.CartItem;
import ufcg.software.engineering.trip.share.models.ItineraryDay;
import ufcg.software.engineering.trip.share.models.TimeConstraint;
import ufcg.software.engineering.trip.share.models.Trip;
import ufcg.software.engineering.trip.share.repository.ActivityRepository;
import ufcg.software.engineering.trip.share.repository.CartItemRepository;
import ufcg.software.engineering.trip.share.repository.ItineraryDayRepository;
import ufcg.software.engineering.trip.share.repository.PlaceRepository;

@Service
public class DailyItineraryService {
    private static final Comparator<Slot> SLOT_ORDER =
            Comparator.comparing(Slot::startsAt).thenComparingInt(Slot::position);
    private static final Comparator<Activity> ACTIVITY_ORDER = Comparator.comparing(Activity::getStartsAt)
            .thenComparingInt(Activity::getPosition).thenComparing(Activity::getId);

    private final TripService trips;
    private final ItineraryDayRepository days;
    private final ActivityRepository activities;
    private final CartItemRepository cart;
    private final PlaceRepository places;
    private final JsonMapper jsonMapper;

    public DailyItineraryService(TripService trips, ItineraryDayRepository days, ActivityRepository activities,
                                 CartItemRepository cart, PlaceRepository places, JsonMapper jsonMapper) {
        this.trips = trips;
        this.days = days;
        this.activities = activities;
        this.cart = cart;
        this.places = places;
        this.jsonMapper = jsonMapper;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DailyItineraryResponse.Days list(UUID tripId, AuthenticatedUser identity) {
        Trip trip = trips.ownedTrip(tripId, identity);
        var counts = activities.countByDay(tripId).stream()
                .collect(Collectors.toMap(ActivityRepository.DayCount::getDayId,
                        ActivityRepository.DayCount::getTotal));
        var summaries = days.findByTripIdOrderByDayAsc(tripId).stream()
                .map(day -> DailyItineraryResponse.DaySummary.from(day, counts.getOrDefault(day.getId(), 0L)))
                .toList();
        return new DailyItineraryResponse.Days(trip.getItineraryRevision(), summaries);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DailyItineraryResponse.Detail detail(UUID tripId, UUID dayId, AuthenticatedUser identity) {
        Trip trip = trips.ownedTrip(tripId, identity);
        ItineraryDay day = findDay(tripId, dayId);
        var saved = activities.findByItineraryDayIdIn(List.of(dayId));
        return new DailyItineraryResponse.Detail(trip.getItineraryRevision(), toDay(day, saved));
    }

    @Transactional
    public DailyItineraryResponse.Saved save(UUID tripId, SaveDailyItineraryRequest request,
                                              AuthenticatedUser identity) {
        Trip trip = trips.ownedTripForUpdate(tripId, identity);
        verifyRevision(trip, request.revision());
        Map<UUID, ItineraryDay> affectedDays = new HashMap<>();
        for (var change : request.days()) {
            if (affectedDays.containsKey(change.dayId())) {
                throw invalid("A day can appear only once");
            }
            validateWindow(change.departureTime(), change.returnTime());
            affectedDays.put(change.dayId(), findDay(tripId, change.dayId()));
        }

        Map<UUID, Activity> originals = activities.findByItineraryDayIdIn(affectedDays.keySet()).stream()
                .collect(Collectors.toMap(Activity::getId, Function.identity()));
        Set<UUID> reusedActivities = new HashSet<>();
        Set<UUID> consumedCartItems = new HashSet<>();
        List<DayChange> changes = new ArrayList<>();
        List<Warning> allWarnings = new ArrayList<>();
        for (var input : request.days()) {
            ItineraryDay day = affectedDays.get(input.dayId());
            Set<Integer> positions = new HashSet<>();
            List<PlannedEntry> entries = new ArrayList<>();
            for (Entry entry : input.activities()) {
                if (!positions.add(entry.position())) {
                    throw invalid("An activity position can appear only once per day");
                }
                entries.add(planEntry(day, entry, originals, reusedActivities, consumedCartItems));
            }
            changes.add(new DayChange(day, input.departureTime(), input.returnTime(), entries));
            List<Slot> slots = entries.stream()
                    .map(entry -> new Slot(entry.startsAt(), entry.details().durationMinutes(), entry.position()))
                    .toList();
            allWarnings.addAll(warnings(day.getId(), input.departureTime(), input.returnTime(), slots));
        }

        Set<UUID> returned = requestedReturns(request.returnToCartActivityIds(), originals, reusedActivities);
        List<Activity> removed = originals.values().stream()
                .filter(activity -> !reusedActivities.contains(activity.getId())).toList();
        Set<UUID> emptiedDays = changes.stream().filter(change -> change.entries().isEmpty())
                .map(change -> change.day().getId()).collect(Collectors.toSet());
        if (removed.stream().anyMatch(activity -> !returned.contains(activity.getId())
                && emptiedDays.contains(activity.getItineraryDay().getId()))) {
            throw invalid("Use explicit confirmation to clear a day");
        }
        confirmWarnings(tripId, request, allWarnings);

        cart.saveAll(returned.stream().map(id -> CartItem.unallocate(trip, originals.get(id))).toList());
        cart.deleteAllById(consumedCartItems);
        activities.deleteAll(removed);
        List<DailyItineraryResponse.Day> saved = new ArrayList<>();
        for (DayChange change : changes) {
            change.day().changeWindow(change.departureTime(), change.returnTime());
            var scheduled = activities.saveAll(change.entries().stream()
                    .map(entry -> applyEntry(change.day(), entry)).toList());
            saved.add(toDay(change.day(), scheduled));
        }
        trip.advanceItineraryRevision();
        return new DailyItineraryResponse.Saved(trip.getItineraryRevision(), saved);
    }

    @Transactional
    public void clear(UUID tripId, UUID dayId, Long revision, boolean confirmed, AuthenticatedUser identity) {
        Trip trip = trips.ownedTripForUpdate(tripId, identity);
        ItineraryDay day = findDay(tripId, dayId);
        if (!confirmed || revision == null || revision < 0) {
            throw invalid("Clearing a day requires explicit confirmation and a revision");
        }
        verifyRevision(trip, revision);
        activities.deleteAll(activities.findByItineraryDayIdIn(List.of(day.getId())));
        trip.advanceItineraryRevision();
    }

    private ItineraryDay findDay(UUID tripId, UUID dayId) {
        return days.findByTripIdAndId(tripId, dayId)
                .orElseThrow(() -> missing("Day not found in this trip"));
    }

    private static void verifyRevision(Trip trip, long revision) {
        if (trip.getItineraryRevision() != revision) {
            throw new DailyItineraryException(STALE_REVISION, "Itinerary revision is out of date",
                    trip.getItineraryRevision(), null, List.of());
        }
    }

    private static void validateWindow(LocalTime departureTime, LocalTime returnTime) {
        if (!departureTime.isBefore(returnTime)) {
            throw invalid("Departure time must be before return time");
        }
        validatePrecision(departureTime);
        validatePrecision(returnTime);
    }

    private static void validatePrecision(LocalTime time) {
        if (time.getNano() % 1_000 != 0) {
            throw invalid("Times must have at most six fractional digits");
        }
    }

    private PlannedEntry planEntry(ItineraryDay day, Entry entry, Map<UUID, Activity> originals,
                                   Set<UUID> reusedActivities, Set<UUID> consumedCartItems) {
        int origins = (entry.activityId() == null ? 0 : 1)
                + (entry.cartItemId() == null ? 0 : 1) + (entry.placeId() == null ? 0 : 1);
        if (origins > 1) {
            throw invalid("An activity can specify only one source");
        }
        if ((entry.latitude() == null) != (entry.longitude() == null)) {
            throw invalid("Latitude and longitude must be provided together");
        }

        Activity original = null;
        Details source = new Details(null, null, null, null, null, null, null, false, TimeConstraint.free());
        if (entry.activityId() != null) {
            original = originals.get(entry.activityId());
            if (original == null) {
                throw missing("Activity not found in the affected days of this trip");
            }
            if (!reusedActivities.add(original.getId())) {
                throw invalid("An existing activity can be scheduled only once");
            }
            source = new Details(original.getPlace(), original.getName(), original.getDescription(),
                    original.getLatitude(), original.getLongitude(), original.getDurationMinutes(),
                    original.getTravelMinutes(), original.isEstimatePending(), original.getTimeConstraint());
        } else if (entry.cartItemId() != null) {
            CartItem item = cart.findByTripIdAndId(day.getTrip().getId(), entry.cartItemId())
                    .orElseThrow(() -> missing("Cart item not found in this trip"));
            if (!consumedCartItems.add(item.getId())) {
                throw invalid("A cart item can be scheduled only once");
            }
            if (item.getItineraryDay() != null && !item.getItineraryDay().getId().equals(day.getId())) {
                throw invalid("A cart item assigned to a day must be scheduled on that day");
            }
            source = new Details(item.getPlace(), item.getName(), item.getDescription(), item.getLatitude(),
                    item.getLongitude(), item.getDurationMinutes(), item.getTravelMinutes(),
                    item.isEstimatePending(), item.getTimeConstraint());
        } else if (entry.placeId() != null) {
            var place = places.findById(entry.placeId()).orElseThrow(() -> missing("Place not found"));
            source = new Details(place, place.getName(), place.getDescription(), place.getLatitude(),
                    place.getLongitude(), place.getEstimatedDurationMinutes(), null, false, TimeConstraint.free());
        }
        Details details = details(entry, source);
        validatePrecision(entry.startsAt());
        validateConstraint(entry.startsAt(), details.durationMinutes(), details.timeConstraint());
        return new PlannedEntry(original, entry.startsAt(), entry.position(), details);
    }

    private static Details details(Entry entry, Details source) {
        String name = entry.name() == null ? source.name() : entry.name();
        Short duration = entry.durationMinutes() == null ? source.durationMinutes() : entry.durationMinutes();
        BigDecimal latitude = entry.latitude() == null ? source.latitude() : entry.latitude();
        BigDecimal longitude = entry.longitude() == null ? source.longitude() : entry.longitude();
        if (name == null || name.isBlank() || name.length() > 160) {
            throw invalid("An activity requires a name up to 160 characters");
        }
        if (duration == null || duration < 1 || duration > 1440) {
            throw invalid("An activity requires a duration from 1 to 1440 minutes");
        }
        if (latitude != null && (latitude.abs().compareTo(BigDecimal.valueOf(90)) > 0
                || longitude.abs().compareTo(BigDecimal.valueOf(180)) > 0)) {
            throw invalid("Activity coordinates are out of range");
        }
        String description = entry.description() == null ? source.description() : entry.description();
        return new Details(source.place(), name, description, latitude, longitude, duration, source.travelMinutes(),
                source.estimatePending() && entry.durationMinutes() == null, source.timeConstraint());
    }

    private static void validateConstraint(LocalTime start, int duration, TimeConstraint constraint) {
        boolean allowed = switch (constraint.type()) {
            case FREE -> true;
            case FIXED_START -> start.equals(constraint.start());
            case WINDOW -> !start.isBefore(constraint.start())
                    && endNanos(start, duration) <= constraint.end().toNanoOfDay();
        };
        if (!allowed) {
            throw invalid("Activity scheduling violates its time constraint");
        }
    }

    private static Set<UUID> requestedReturns(List<UUID> requested, Map<UUID, Activity> originals,
                                               Set<UUID> reusedActivities) {
        Set<UUID> returned = new HashSet<>();
        if (requested == null) {
            return returned;
        }
        for (UUID id : requested) {
            if (!originals.containsKey(id)) {
                throw missing("Activity to return not found in the affected days of this trip");
            }
            if (reusedActivities.contains(id) || !returned.add(id)) {
                throw invalid("An activity can be scheduled or returned to the cart only once");
            }
        }
        return returned;
    }

    private void confirmWarnings(UUID tripId, SaveDailyItineraryRequest request, List<Warning> warnings) {
        if (warnings.isEmpty()) {
            return;
        }
        var content = new SaveDailyItineraryRequest(request.revision(), request.days(),
                request.returnToCartActivityIds(), null);
        byte[] encoded = jsonMapper.writeValueAsBytes(List.of(tripId, content, warnings));
        String confirmation;
        try {
            confirmation = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(encoded));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
        if (!confirmation.equals(request.confirmation())) {
            throw new DailyItineraryException(WARNINGS, "Itinerary warnings require confirmation",
                    request.revision(), confirmation, warnings);
        }
    }

    private static Activity applyEntry(ItineraryDay day, PlannedEntry entry) {
        if (entry.original() == null) {
            return Activity.create(day, entry.startsAt(), entry.position(), entry.details());
        }
        entry.original().schedule(day, entry.startsAt(), entry.position(), entry.details());
        return entry.original();
    }

    private static DailyItineraryResponse.Day toDay(ItineraryDay day, List<Activity> activities) {
        var ordered = activities.stream().sorted(ACTIVITY_ORDER).toList();
        var entries = ordered.stream().map(activity -> DailyItineraryResponse.Entry.from(day, activity)).toList();
        var slots = ordered.stream()
                .map(activity -> new Slot(activity.getStartsAt(), activity.getDurationMinutes(), activity.getPosition()))
                .toList();
        return DailyItineraryResponse.Day.from(day, entries,
                warnings(day.getId(), day.getDepartureTime(), day.getReturnTime(), slots));
    }

    private static List<Warning> warnings(UUID dayId, LocalTime departure, LocalTime returns, List<Slot> slots) {
        List<Warning> warnings = new ArrayList<>();
        List<Slot> ordered = slots.stream().sorted(SLOT_ORDER).toList();
        for (int index = 0; index < ordered.size(); index++) {
            Slot slot = ordered.get(index);
            long end = endNanos(slot.startsAt(), slot.duration());
            if (slot.startsAt().isBefore(departure) || end > returns.toNanoOfDay()) {
                warnings.add(new Warning(OUTSIDE_DAY_WINDOW, dayId, List.of(slot.position())));
            }
            for (int next = index + 1; next < ordered.size(); next++) {
                Slot other = ordered.get(next);
                if (other.startsAt().toNanoOfDay() >= end) {
                    break;
                }
                warnings.add(new Warning(OVERLAP, dayId, List.of(slot.position(), other.position())));
            }
        }
        return warnings;
    }

    private static long endNanos(LocalTime startsAt, int duration) {
        return startsAt.toNanoOfDay() + duration * 60_000_000_000L;
    }

    private static DailyItineraryException invalid(String message) {
        return new DailyItineraryException(INVALID_REQUEST, message);
    }

    private static DailyItineraryException missing(String message) {
        return new DailyItineraryException(RESOURCE_NOT_FOUND, message);
    }

    private record Slot(LocalTime startsAt, int duration, int position) {}

    private record PlannedEntry(Activity original, LocalTime startsAt, int position, Details details) {}

    private record DayChange(ItineraryDay day, LocalTime departureTime, LocalTime returnTime,
                             List<PlannedEntry> entries) {}
}

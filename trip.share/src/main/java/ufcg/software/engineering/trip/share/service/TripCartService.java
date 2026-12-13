package ufcg.software.engineering.trip.share.service;

import static ufcg.software.engineering.trip.share.dto.CartItemAdditionConflictResponse.WarningCode.DUPLICATE_PLACE;
import static ufcg.software.engineering.trip.share.dto.CartItemAdditionConflictResponse.WarningCode.OUTSIDE_DAY_WINDOW;
import static ufcg.software.engineering.trip.share.dto.CartItemAdditionConflictResponse.WarningCode.OVERLAP;
import static ufcg.software.engineering.trip.share.exceptions.CartItemException.Reason.INVALID_REQUEST;
import static ufcg.software.engineering.trip.share.exceptions.CartItemException.Reason.RESOURCE_NOT_FOUND;
import static ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException.Reason.SOURCE_UNAVAILABLE;
import static ufcg.software.engineering.trip.share.service.utils.ItineraryTiming.endNanos;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import ufcg.software.engineering.trip.share.dto.AddCartItemRequest;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionConflictResponse.Warning;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionResponse;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionResponse.CartEntry;
import ufcg.software.engineering.trip.share.dto.CartItemResponse;
import ufcg.software.engineering.trip.share.dto.CartItemTimeConstraintResponse;
import ufcg.software.engineering.trip.share.dto.CartItemTimeConstraintResponse.WarningCode;
import ufcg.software.engineering.trip.share.dto.DailyItineraryResponse;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceData;
import ufcg.software.engineering.trip.share.dto.TripCartResponse;
import ufcg.software.engineering.trip.share.dto.UpdateCartItemRequest;
import ufcg.software.engineering.trip.share.dto.UpdateCartItemTimeConstraintRequest;
import ufcg.software.engineering.trip.share.exceptions.CartItemException;
import ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException;
import ufcg.software.engineering.trip.share.models.Activity;
import ufcg.software.engineering.trip.share.models.CartItem;
import ufcg.software.engineering.trip.share.models.Destination;
import ufcg.software.engineering.trip.share.models.ItineraryDay;
import ufcg.software.engineering.trip.share.models.Place;
import ufcg.software.engineering.trip.share.models.PlaceOpeningHours;
import ufcg.software.engineering.trip.share.models.TimeConstraint;
import ufcg.software.engineering.trip.share.models.TimeConstraintType;
import ufcg.software.engineering.trip.share.models.Trip;
import ufcg.software.engineering.trip.share.repository.ActivityRepository;
import ufcg.software.engineering.trip.share.repository.CartItemRepository;
import ufcg.software.engineering.trip.share.repository.ItineraryDayRepository;
import ufcg.software.engineering.trip.share.repository.PlaceOpeningHoursRepository;
import ufcg.software.engineering.trip.share.repository.PlaceRepository;
import ufcg.software.engineering.trip.share.service.utils.ItineraryTiming;
import ufcg.software.engineering.trip.share.service.utils.PlanningConfirmation;

@Service
public class TripCartService {
    private static final int MAX_ITEM_NAME_LENGTH = 160;
    private static final long MINUTE_NANOS = 60_000_000_000L;
    private static final long DAY_NANOS = 24 * 60 * MINUTE_NANOS;
    private static final Comparator<Activity> ACTIVITY_ORDER = Comparator.comparing(Activity::getStartsAt)
            .thenComparingInt(Activity::getPosition).thenComparing(Activity::getId);
    private static final Comparator<ItineraryDay> DAY_ORDER = Comparator.comparing(ItineraryDay::getDay)
            .thenComparing(ItineraryDay::getId);

    private final TripService trips;
    private final ItineraryDayRepository days;
    private final PlaceRepository places;
    private final PlaceOpeningHoursRepository openingHours;
    private final CartItemRepository cart;
    private final ActivityRepository activities;
    private final ExternalPlaceClient externalPlaces;
    private final JsonMapper jsonMapper;
    private final TransactionTemplate writeTransaction;

    public TripCartService(TripService trips, ItineraryDayRepository days, PlaceRepository places,
                           PlaceOpeningHoursRepository openingHours, CartItemRepository cart,
                           ActivityRepository activities, ExternalPlaceClient externalPlaces,
                           JsonMapper jsonMapper, PlatformTransactionManager transactionManager) {
        this.trips = trips;
        this.days = days;
        this.places = places;
        this.openingHours = openingHours;
        this.cart = cart;
        this.activities = activities;
        this.externalPlaces = externalPlaces;
        this.jsonMapper = jsonMapper;
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.writeTransaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TripCartResponse list(UUID tripId, AuthenticatedUser identity) {
        trips.ownedTrip(tripId, identity);
        List<CartItem> items = cart.findByTripIdWithDayAndPlaceOrderByCreatedAtAscIdAsc(tripId);
        List<CartEntry> global = new ArrayList<>();
        Map<ItineraryDay, List<CartEntry>> byDay = new TreeMap<>(DAY_ORDER);
        for (CartItem item : items) {
            CartEntry entry = CartEntry.from(item);
            if (item.getItineraryDay() == null) {
                global.add(entry);
            } else {
                byDay.computeIfAbsent(item.getItineraryDay(), ignored -> new ArrayList<>()).add(entry);
            }
        }
        List<TripCartResponse.DayCart> dayCarts = byDay.entrySet().stream()
                .map(entry -> new TripCartResponse.DayCart(entry.getKey().getId(), entry.getKey().getDay(),
                        List.copyOf(entry.getValue())))
                .toList();
        return new TripCartResponse(items.size(), List.copyOf(global), dayCarts);
    }

    public CartItemAdditionResponse add(UUID tripId, AddCartItemRequest request, AuthenticatedUser identity) {
        validate(request);
        ExternalPlaceData external = request.placeId() == null ? fetchIfMissing(tripId, request, identity) : null;
        return writeTransaction.execute(status -> addUnderLock(tripId, request, identity, external));
    }

    public CartItemResponse update(UUID tripId, UUID itemId, UpdateCartItemRequest request,
                                   AuthenticatedUser identity) {
        if (request.durationMinutes() != null) {
            validateDuration(request.durationMinutes());
        }
        return writeTransaction.execute(status -> updateUnderLock(tripId, itemId, request, identity));
    }

    public void delete(UUID tripId, UUID itemId, AuthenticatedUser identity) {
        writeTransaction.executeWithoutResult(status -> {
            trips.ownedTripForUpdate(tripId, identity);
            CartItem item = findCartItem(tripId, itemId);
            cart.delete(item);
        });
    }

    public CartItemTimeConstraintResponse updateTimeConstraint(UUID tripId, UUID itemId,
                                                               UpdateCartItemTimeConstraintRequest request,
                                                               AuthenticatedUser identity) {
        TimeConstraint constraint = validateAndBuildConstraint(request);
        return writeTransaction.execute(status -> updateTimeConstraintUnderLock(tripId, itemId, constraint, identity));
    }

    private CartItemResponse updateUnderLock(UUID tripId, UUID itemId, UpdateCartItemRequest request,
                                             AuthenticatedUser identity) {
        trips.ownedTripForUpdate(tripId, identity);
        CartItem item = findCartItem(tripId, itemId);
        if (request.dayId() != null) {
            item.assignDay(findDay(tripId, request.dayId()));
        }
        if (request.durationMinutes() != null) {
            validateConstraintWindow(item.getTimeConstraint(), request.durationMinutes());
            item.updateDuration(request.durationMinutes().shortValue());
        }
        CartItem saved = cart.save(item);
        return new CartItemResponse(CartEntry.from(saved), cart.countByTripId(tripId));
    }

    private CartItemTimeConstraintResponse updateTimeConstraintUnderLock(UUID tripId, UUID itemId,
                                                                         TimeConstraint constraint,
                                                                         AuthenticatedUser identity) {
        trips.ownedTripForUpdate(tripId, identity);
        CartItem item = findCartItem(tripId, itemId);
        validateConstraintWindow(constraint, item.getDurationMinutes());
        item.updateTimeConstraint(constraint);
        CartItem saved = cart.save(item);
        List<WarningCode> warnings = checkOpeningHours(tripId, saved);
        return new CartItemTimeConstraintResponse(CartEntry.from(saved), warnings);
    }

    private List<WarningCode> checkOpeningHours(UUID tripId, CartItem item) {
        TimeConstraint constraint = item.getTimeConstraint();
        if (constraint.type() == TimeConstraintType.FREE || item.getPlace() == null) {
            return List.of();
        }
        List<PlaceOpeningHours> hours = openingHours.findByPlaceIdOrderByWeekdayAscOpensAtAsc(item.getPlace().getId());
        if (hours.isEmpty()) {
            return List.of();
        }
        Set<Integer> weekdays = item.getItineraryDay() != null
                ? Set.of(item.getItineraryDay().getDay().getDayOfWeek().getValue())
                : days.findByTripIdOrderByDayAsc(tripId).stream()
                        .map(day -> day.getDay().getDayOfWeek().getValue())
                        .collect(Collectors.toSet());
        if (weekdays.isEmpty()) {
            return List.of();
        }
        long durationNanos = item.getDurationMinutes() * MINUTE_NANOS;
        boolean fitsAnyDay = weekdays.stream()
                .anyMatch(weekday -> fitsOpeningHoursOnWeekday(constraint, durationNanos, weekday, hours));
        return fitsAnyDay ? List.of() : List.of(WarningCode.OUTSIDE_OPENING_HOURS);
    }

    private static boolean fitsOpeningHoursOnWeekday(TimeConstraint constraint, long durationNanos,
                                                     int weekday, List<PlaceOpeningHours> hours) {
        int previousWeekday = weekday == 1 ? 7 : weekday - 1;
        for (PlaceOpeningHours interval : hours) {
            int intervalDay = interval.getWeekday();
            LocalTime opensAt = interval.getOpensAt();
            LocalTime closesAt = interval.getClosesAt();
            boolean crossesMidnight = !closesAt.isAfter(opensAt);
            if (intervalDay == weekday) {
                long openStart = opensAt.toNanoOfDay();
                long openEnd = crossesMidnight ? closesAt.toNanoOfDay() + DAY_NANOS : closesAt.toNanoOfDay();
                if (fitsInterval(constraint, durationNanos, openStart, openEnd)) {
                    return true;
                }
            }
            if (intervalDay == previousWeekday && closesAt.isBefore(opensAt)) {
                if (fitsInterval(constraint, durationNanos, 0L, closesAt.toNanoOfDay())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean fitsInterval(TimeConstraint constraint, long durationNanos, long openStart, long openEnd) {
        if (constraint.type() == TimeConstraintType.FIXED_START) {
            long visitStart = constraint.start().toNanoOfDay();
            return visitStart >= openStart && visitStart + durationNanos <= openEnd;
        }
        long winStart = constraint.start().toNanoOfDay();
        long winEnd = constraint.end().toNanoOfDay();
        long overlapStart = Math.max(winStart, openStart);
        long overlapEnd = Math.min(winEnd, openEnd);
        return overlapEnd - overlapStart >= durationNanos;
    }

    private ExternalPlaceData fetchIfMissing(UUID tripId, AddCartItemRequest request, AuthenticatedUser identity) {
        trips.ownedTrip(tripId, identity);
        if (request.dayId() != null) {
            findDay(tripId, request.dayId());
        }
        if (places.findBySourceAndExternalId(request.source(), request.externalId()).isPresent()) {
            return null;
        }
        ExternalPlaceData external = externalPlaces.findByExternalId(request.externalId())
                .orElseThrow(TripCartService::placeNotFound);
        if (!request.externalId().equals(external.externalId()) || external.name() == null
                || external.name().isBlank()) {
            throw new ExternalPlaceException(SOURCE_UNAVAILABLE);
        }
        return external;
    }

    private CartItemAdditionResponse addUnderLock(UUID tripId, AddCartItemRequest request, AuthenticatedUser identity,
                                                  ExternalPlaceData external) {
        Trip trip = trips.ownedTripForUpdate(tripId, identity);
        ItineraryDay day = request.dayId() == null ? null : findDay(tripId, request.dayId());
        Optional<Place> knownPlace = request.placeId() == null
                ? places.findBySourceAndExternalId(request.source(), request.externalId())
                : places.findById(request.placeId());
        if (knownPlace.isEmpty() && external == null) {
            throw placeNotFound();
        }

        List<UUID> matchingCart = knownPlace.map(place -> cart.findIdsByTripIdAndPlaceId(tripId, place.getId()))
                .orElseGet(List::of);
        List<UUID> matchingActivities = knownPlace.map(place -> activities.findIdsByTripIdAndPlaceId(tripId, place.getId()))
                .orElseGet(List::of);
        List<Warning> warnings = new ArrayList<>();
        if (!matchingCart.isEmpty() || !matchingActivities.isEmpty()) {
            warnings.add(new Warning(DUPLICATE_PLACE, null, List.of()));
        }
        int position = request.startsAt() == null ? 0 : checkSchedule(day, request, warnings);
        confirmWarnings(trip, request, warnings, matchingCart, matchingActivities);

        Place place = knownPlace.orElseGet(() -> importPlace(external, trip.getDestination()));
        var details = new Activity.Details(place, snapshotName(place.getName()), place.getDescription(),
                place.getLatitude(), place.getLongitude(), request.durationMinutes().shortValue(), null, false,
                TimeConstraint.free());
        if (request.startsAt() == null) {
            CartEntry item = CartEntry.from(cart.save(CartItem.create(trip, day, details)));
            return new CartItemAdditionResponse(item, null, null, cart.countByTripId(tripId));
        }
        Activity activity = activities.save(Activity.create(day, request.startsAt(), position, details));
        trip.advanceItineraryRevision();
        return new CartItemAdditionResponse(null, DailyItineraryResponse.Entry.from(day, activity),
                trip.getItineraryRevision(), cart.countByTripId(tripId));
    }

    private int checkSchedule(ItineraryDay day, AddCartItemRequest request, List<Warning> warnings) {
        List<Activity> existing = activities.findByItineraryDayIdIn(List.of(day.getId()));
        var occupied = existing.stream().map(Activity::getPosition).collect(Collectors.toSet());
        int position = 0;
        while (occupied.contains(position)) {
            position++;
        }
        LocalTime start = request.startsAt();
        int duration = request.durationMinutes();
        if (ItineraryTiming.outsideWindow(start, duration, day.getDepartureTime(), day.getReturnTime())) {
            warnings.add(new Warning(OUTSIDE_DAY_WINDOW, day.getId(), List.of(position)));
        }
        for (Activity activity : existing.stream().sorted(ACTIVITY_ORDER).toList()) {
            LocalTime existingStart = activity.getStartsAt();
            if (existingStart.toNanoOfDay() >= endNanos(start, duration)) {
                break;
            }
            if (start.toNanoOfDay() < endNanos(existingStart, activity.getDurationMinutes())) {
                int previous = activity.getPosition();
                boolean addedFirst = start.isBefore(existingStart) || start.equals(existingStart) && position < previous;
                warnings.add(new Warning(OVERLAP, day.getId(),
                        addedFirst ? List.of(position, previous) : List.of(previous, position)));
            }
        }
        return position;
    }

    private void confirmWarnings(Trip trip, AddCartItemRequest request, List<Warning> warnings,
                                 List<UUID> matchingCart, List<UUID> matchingActivities) {
        if (warnings.isEmpty()) {
            return;
        }
        var content = new AddCartItemRequest(request.placeId(), request.source(), request.externalId(),
                request.durationMinutes(), request.dayId(), request.startsAt(), null);
        long revision = trip.getItineraryRevision();
        String token = PlanningConfirmation.token(jsonMapper,
                List.of(trip.getId(), content, revision, matchingCart, matchingActivities, warnings));
        if (!token.equals(request.confirmation())) {
            throw new CartItemException(revision, token, List.copyOf(warnings));
        }
    }

    private Place importPlace(ExternalPlaceData place, Destination destination) {
        var location = place.location();
        String country = countryCode(location == null ? null : location.country());
        BigDecimal latitude = place.latitude();
        BigDecimal longitude = place.longitude();
        if (latitude == null || longitude == null || latitude.abs().compareTo(BigDecimal.valueOf(90)) > 0
                || longitude.abs().compareTo(BigDecimal.valueOf(180)) > 0) {
            latitude = null;
            longitude = null;
        }
        String address = location == null ? null : location.formattedAddress();
        if (location != null && (address == null || address.isBlank())) {
            address = location.address();
        }
        List<String> neighborhoods = location == null ? null : location.neighborhood();
        String neighborhood = neighborhoods == null ? null : neighborhoods.stream().filter(Objects::nonNull)
                .filter(value -> !value.isBlank()).findFirst().orElse(null);
        String category = place.categories() == null ? null : place.categories().stream().filter(Objects::nonNull)
                .map(ExternalPlaceData.Category::name).filter(Objects::nonNull).findFirst().orElse(null);
        String photo = place.photos() == null ? null : place.photos().stream().filter(Objects::nonNull)
                .map(ExternalPlaceData.Photo::url).filter(Objects::nonNull).findFirst().orElse(null);
        Short price = place.price() == null || place.price() < 1 || place.price() > 4 ? null : place.price().shortValue();
        places.insertExternalPlace(place.source(), place.externalId(), place.name().strip(), place.description(), address,
                location == null ? null : location.region(), country, latitude, longitude, place.sourceUrl(), category,
                neighborhood, photo, price, destination == null ? null : destination.getId());
        // A concurrent import can win the unique key. Read its committed row in a new statement.
        return places.findBySourceAndExternalId(place.source(), place.externalId()).orElseThrow(TripCartService::placeNotFound);
    }

    private ItineraryDay findDay(UUID tripId, UUID dayId) {
        return days.findByTripIdAndId(tripId, dayId)
                .orElseThrow(() -> new CartItemException(RESOURCE_NOT_FOUND, "Day not found in this trip"));
    }

    private CartItem findCartItem(UUID tripId, UUID itemId) {
        return cart.findByTripIdAndId(tripId, itemId)
                .orElseThrow(() -> new CartItemException(RESOURCE_NOT_FOUND, "Cart item not found"));
    }

    private static void validate(AddCartItemRequest request) {
        validateDuration(request.durationMinutes());
        if (request.placeId() == null ? !ExternalPlaceData.SOURCE.equals(request.source())
                || request.externalId() == null || request.externalId().isBlank()
                : request.source() != null || request.externalId() != null) {
            throw new CartItemException(INVALID_REQUEST, "Provide placeId or a valid source and externalId");
        }
        if (request.startsAt() != null) {
            if (request.dayId() == null) {
                throw new CartItemException(INVALID_REQUEST, "A start time requires a day");
            }
            if (!ItineraryTiming.hasMicrosecondPrecision(request.startsAt())) {
                throw new CartItemException(INVALID_REQUEST, "Times must have at most six fractional digits");
            }
        }
    }

    private static void validateDuration(Integer durationMinutes) {
        if (durationMinutes == null || durationMinutes < 1 || durationMinutes > 1440) {
            throw new CartItemException(INVALID_REQUEST, "Duration must be from 1 to 1440 minutes");
        }
    }

    private static TimeConstraint validateAndBuildConstraint(UpdateCartItemTimeConstraintRequest request) {
        if (request.type() == null) {
            throw new CartItemException(INVALID_REQUEST, "Time constraint type is required");
        }
        LocalTime start = request.start();
        LocalTime end = request.end();
        if ((start != null && !ItineraryTiming.hasMicrosecondPrecision(start))
                || (end != null && !ItineraryTiming.hasMicrosecondPrecision(end))) {
            throw new CartItemException(INVALID_REQUEST, "Times must have at most six fractional digits");
        }
        switch (request.type()) {
            case FREE -> {
                if (start != null || end != null) {
                    throw new CartItemException(INVALID_REQUEST,
                            "Free time constraint must not define start or end times");
                }
            }
            case FIXED_START -> {
                if (start == null || end != null) {
                    throw new CartItemException(INVALID_REQUEST,
                            "Fixed start constraint requires start and no end time");
                }
            }
            case WINDOW -> {
                if (start == null || end == null || !end.isAfter(start)) {
                    throw new CartItemException(INVALID_REQUEST,
                            "Window constraint requires start and end times with end after start");
                }
            }
        }
        return new TimeConstraint(request.type(), start, end);
    }

    private static void validateConstraintWindow(TimeConstraint constraint, int durationMinutes) {
        if (constraint.type() == TimeConstraintType.WINDOW) {
            long windowNanos = constraint.end().toNanoOfDay() - constraint.start().toNanoOfDay();
            if (windowNanos < durationMinutes * MINUTE_NANOS) {
                throw new CartItemException(INVALID_REQUEST,
                        "Constraint window must be at least as long as duration");
            }
        }
    }

    private static String countryCode(String country) {
        String normalized = country == null ? "" : country.strip().toUpperCase(Locale.ROOT);
        return normalized.matches("[A-Z]{2}") ? normalized : null;
    }

    private static String snapshotName(String placeName) {
        String name = placeName.strip();
        int length = name.codePointCount(0, name.length());
        return name.substring(0, name.offsetByCodePoints(0, Math.min(length, MAX_ITEM_NAME_LENGTH)));
    }

    private static CartItemException placeNotFound() {
        return new CartItemException(RESOURCE_NOT_FOUND, "Place not found");
    }
}

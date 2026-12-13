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
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import ufcg.software.engineering.trip.share.dto.AddCartItemRequest;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionConflictResponse.Warning;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionResponse;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionResponse.CartEntry;
import ufcg.software.engineering.trip.share.dto.DailyItineraryResponse;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceData;
import ufcg.software.engineering.trip.share.exceptions.CartItemException;
import ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException;
import ufcg.software.engineering.trip.share.models.Activity;
import ufcg.software.engineering.trip.share.models.CartItem;
import ufcg.software.engineering.trip.share.models.Destination;
import ufcg.software.engineering.trip.share.models.ItineraryDay;
import ufcg.software.engineering.trip.share.models.Place;
import ufcg.software.engineering.trip.share.models.TimeConstraint;
import ufcg.software.engineering.trip.share.models.Trip;
import ufcg.software.engineering.trip.share.repository.ActivityRepository;
import ufcg.software.engineering.trip.share.repository.CartItemRepository;
import ufcg.software.engineering.trip.share.repository.ItineraryDayRepository;
import ufcg.software.engineering.trip.share.repository.PlaceRepository;
import ufcg.software.engineering.trip.share.service.utils.ItineraryTiming;
import ufcg.software.engineering.trip.share.service.utils.PlanningConfirmation;

@Service
public class TripCartService {
    private static final int MAX_ITEM_NAME_LENGTH = 160;
    private static final Comparator<Activity> ACTIVITY_ORDER = Comparator.comparing(Activity::getStartsAt)
            .thenComparingInt(Activity::getPosition).thenComparing(Activity::getId);

    private final TripService trips;
    private final ItineraryDayRepository days;
    private final PlaceRepository places;
    private final CartItemRepository cart;
    private final ActivityRepository activities;
    private final ExternalPlaceClient externalPlaces;
    private final JsonMapper jsonMapper;
    private final TransactionTemplate writeTransaction;

    public TripCartService(TripService trips, ItineraryDayRepository days, PlaceRepository places,
                           CartItemRepository cart, ActivityRepository activities, ExternalPlaceClient externalPlaces,
                           JsonMapper jsonMapper, PlatformTransactionManager transactionManager) {
        this.trips = trips;
        this.days = days;
        this.places = places;
        this.cart = cart;
        this.activities = activities;
        this.externalPlaces = externalPlaces;
        this.jsonMapper = jsonMapper;
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.writeTransaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public CartItemAdditionResponse add(UUID tripId, AddCartItemRequest request, AuthenticatedUser identity) {
        validate(request);
        ExternalPlaceData external = request.placeId() == null ? fetchIfMissing(tripId, request, identity) : null;
        return writeTransaction.execute(status -> addUnderLock(tripId, request, identity, external));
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

    private static void validate(AddCartItemRequest request) {
        if (request.durationMinutes() == null || request.durationMinutes() < 1 || request.durationMinutes() > 1440) {
            throw new CartItemException(INVALID_REQUEST, "Duration must be from 1 to 1440 minutes");
        }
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

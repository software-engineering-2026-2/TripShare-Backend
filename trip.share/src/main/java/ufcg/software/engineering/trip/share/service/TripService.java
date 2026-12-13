package ufcg.software.engineering.trip.share.service;

import static ufcg.software.engineering.trip.share.exceptions.AuthException.Reason.USER_NOT_FOUND;
import static ufcg.software.engineering.trip.share.exceptions.AuthException.Reason.USER_SUSPENDED;
import static ufcg.software.engineering.trip.share.exceptions.DestinationException.Reason.DESTINATION_NOT_FOUND;
import static ufcg.software.engineering.trip.share.exceptions.TripException.Reason.CONFIRMATION_REQUIRED;
import static ufcg.software.engineering.trip.share.exceptions.TripException.Reason.INVALID_PAGINATION;
import static ufcg.software.engineering.trip.share.exceptions.TripException.Reason.INVALID_PERIOD;
import static ufcg.software.engineering.trip.share.exceptions.TripException.Reason.TRIP_FORBIDDEN;
import static ufcg.software.engineering.trip.share.exceptions.TripException.Reason.TRIP_NOT_FOUND;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ufcg.software.engineering.trip.share.dto.*;
import ufcg.software.engineering.trip.share.exceptions.AuthException;
import ufcg.software.engineering.trip.share.exceptions.DestinationException;
import ufcg.software.engineering.trip.share.exceptions.TripException;
import ufcg.software.engineering.trip.share.exceptions.PlannedDatesConflictException;
import ufcg.software.engineering.trip.share.exceptions.TripPeriodConflictException;
import ufcg.software.engineering.trip.share.models.*;
import ufcg.software.engineering.trip.share.repository.*;

@Service
public class TripService {
    private static final int MAX_PAGE_SIZE = 100;

    private final TripRepository tripRepository;
    private final UserRepository userRepository;
    private final PlaceRepository placeRepository;
    private final ItineraryDayRepository dayRepository;
    private final DestinationRepository destinationRepository;

    public TripService(TripRepository tripRepository,
                       UserRepository userRepository,
                       PlaceRepository placeRepository, ItineraryDayRepository dayRepository,
                       DestinationRepository destinationRepository) {
        this.tripRepository = tripRepository;
        this.userRepository = userRepository;
        this.placeRepository = placeRepository;
        this.dayRepository = dayRepository;
        this.destinationRepository = destinationRepository;
    }

    @Transactional
    public TripResponse createTrip(CreateTripRequest request, AuthenticatedUser identity) {
        User user = activeUser(identity);
        validatePeriod(request.startDate(), request.endDate());
        Trip trip = Trip.create(user, request.name(), request.origin(), request.startDate(), request.endDate());
        changeDestination(trip, request.destinationId());
        trip = tripRepository.saveAndFlush(trip);
        createMissingDays(trip, Set.of());
        return TripResponse.from(trip);
    }

    @Transactional(readOnly = true)
    public TripsResponse listTrips(AuthenticatedUser identity, int page, int size) {
        User user = activeUser(identity);
        validatePagination(page, size);
        PageRequest pageable = PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("startDate"), Sort.Order.asc("id")));
        // JPA limits query offsets to int; pages past that range must still be empty pages.
        Page<Trip> trips = pageable.getOffset() > Integer.MAX_VALUE
                ? new PageImpl<>(List.of(), pageable, tripRepository.countByUserId(user.getId()))
                : tripRepository.findByUserId(user.getId(), pageable);
        return TripsResponse.from(trips.map(TripResponse::from));
    }

    @Transactional(readOnly = true)
    public TripResponse getTrip(UUID tripId, AuthenticatedUser identity) {
        return TripResponse.from(ownedTrip(tripId, identity));
    }

    @Transactional
    public TripResponse updateTrip(UUID tripId, UpdateTripRequest request, AuthenticatedUser identity) {
        Trip trip = ownedTripForUpdate(tripId, identity);
        LocalDate startDate = request.startDate() != null ? request.startDate() : trip.getStartDate();
        LocalDate endDate = request.endDate() != null ? request.endDate() : trip.getEndDate();
        validatePeriod(startDate, endDate);

        Set<LocalDate> retainedDates = null;
        // Itineraries must stay inside the trip period (also enforced by trg_trips_period).
        if (!startDate.equals(trip.getStartDate()) || !endDate.equals(trip.getEndDate())) {
            List<ItineraryConflict> conflicts =
                    tripRepository.findItinerariesOutsidePeriod(tripId, startDate, endDate);
            if (!conflicts.isEmpty()) {
                throw new TripPeriodConflictException(conflicts);
            }
            List<LocalDate> blocked = tripRepository.findPlannedDatesOutsidePeriod(tripId, startDate, endDate,
                    LocalTime.of(8, 0), LocalTime.of(20, 0));
            if (!blocked.isEmpty()) {
                throw new PlannedDatesConflictException(blocked);
            }
            List<ItineraryDay> days = dayRepository.findByTripIdOrderByDayAsc(tripId);
            List<ItineraryDay> removed = days.stream()
                    .filter(day -> day.getDay().isBefore(startDate) || day.getDay().isAfter(endDate)).toList();
            dayRepository.deleteAll(removed);
            dayRepository.flush();
            retainedDates = days.stream().map(ItineraryDay::getDay)
                    .filter(day -> !day.isBefore(startDate) && !day.isAfter(endDate))
                    .collect(Collectors.toSet());
            trip.advanceItineraryRevision();
        }

        trip.update(request.name(), request.origin(), startDate, endDate);
        changeDestination(trip, request.destinationId());
        trip = tripRepository.saveAndFlush(trip);
        if (retainedDates != null) {
            createMissingDays(trip, retainedDates);
        }
        return TripResponse.from(trip);
    }

    /** A null ID keeps the current destination. */
    private void changeDestination(Trip trip, UUID destinationId) {
        if (destinationId != null) {
            trip.changeDestination(destinationRepository.findById(destinationId)
                    .orElseThrow(() -> new DestinationException(DESTINATION_NOT_FOUND)));
        }
    }

    private void createMissingDays(Trip trip, Set<LocalDate> existingDates) {
        dayRepository.saveAll(trip.getStartDate().datesUntil(trip.getEndDate().plusDays(1))
                .filter(date -> !existingDates.contains(date))
                .map(date -> ItineraryDay.create(trip, date)).toList());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TripDeletePreview previewDeletion(UUID tripId, AuthenticatedUser identity, int page, int size) {
        ownedTrip(tripId, identity);
        validatePagination(page, size);
        int pageSize = Math.min(size, MAX_PAGE_SIZE);
        long offset = (long) page * pageSize;
        long total = tripRepository.countItineraries(tripId);
        // Skipping the query past the last page also avoids an int overflow of the offset.
        List<TripDeletePreview.ItineraryImpact> content = offset < total
                ? tripRepository.findDeletionImpact(tripId, PageRequest.of(page, pageSize))
                : List.of();
        return new TripDeletePreview(content, page, pageSize, total, (total + pageSize - 1) / pageSize,
                offset + pageSize >= total, tripRepository.countDays(tripId),
                tripRepository.countActivities(tripId), tripRepository.countCartItems(tripId));
    }

    @Transactional
    public void deleteTrip(UUID tripId, AuthenticatedUser identity, boolean confirmed) {
        Trip trip = ownedTripForUpdate(tripId, identity);
        if (!confirmed) {
            throw new TripException(CONFIRMATION_REQUIRED);
        }
        tripRepository.delete(trip);
    }

    @Transactional(readOnly = true)
    public TripPlacesResponse getPlacesTrip(UUID tripId, AuthenticatedUser identity, int page, int size) {
        ownedTrip(tripId, identity);
        validatePagination(page, size);
        Page<Place> places = placeRepository.findUsedByTrip(
                tripId, PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE)));
        return TripPlacesResponse.from(places.map(TripService::toPlaceResponse));
    }

    /** Profile of the token owner; rejects missing and suspended ones. */
    public User activeUser(AuthenticatedUser identity) {
        User user = userRepository.findByAuthUuid(identity.uid())
                .orElseThrow(() -> new AuthException(USER_NOT_FOUND));
        if (user.getStatus() == UserStatus.SUSPENDED) {
            throw new AuthException(USER_SUSPENDED);
        }
        return user;
    }

    public Trip ownedTripForUpdate(UUID tripId, AuthenticatedUser identity) {
        return resolveOwnedTrip(tripId, identity, true);
    }

    @Transactional(readOnly = true)
    public Trip ownedTrip(UUID tripId, AuthenticatedUser identity) {
        return resolveOwnedTrip(tripId, identity, false);
    }

    private Trip resolveOwnedTrip(UUID tripId, AuthenticatedUser identity, boolean lock) {
        User user = activeUser(identity);
        Trip trip = (lock ? tripRepository.findForUpdate(tripId) : tripRepository.findById(tripId))
                .orElseThrow(() -> new TripException(TRIP_NOT_FOUND));
        if (!trip.getUser().getId().equals(user.getId())) {
            throw new TripException(TRIP_FORBIDDEN);
        }
        return trip;
    }

    private static void validatePeriod(LocalDate startDate, LocalDate endDate) {
        if (endDate.isBefore(startDate)) {
            throw new TripException(INVALID_PERIOD);
        }
    }

    private static void validatePagination(int page, int size) {
        if (page < 0 || size < 1) {
            throw new TripException(INVALID_PAGINATION);
        }
    }

    private static PlaceResponse toPlaceResponse(Place place) {
        return new PlaceResponse(
                place.getId(),
                place.getName(),
                place.getDescription(),
                place.getAddress(),
                place.getRegion(),
                place.getCountryCode(),
                place.getLatitude(),
                place.getLongitude());
    }
}

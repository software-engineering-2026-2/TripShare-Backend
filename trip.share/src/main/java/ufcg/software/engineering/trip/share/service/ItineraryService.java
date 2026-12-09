package ufcg.software.engineering.trip.share.service;

import static ufcg.software.engineering.trip.share.exceptions.AuthException.Reason.USER_NOT_FOUND;
import static ufcg.software.engineering.trip.share.exceptions.AuthException.Reason.USER_SUSPENDED;
import static ufcg.software.engineering.trip.share.exceptions.ItineraryException.Reason.*;
import static ufcg.software.engineering.trip.share.exceptions.TripException.Reason.INVALID_PAGINATION;
import static ufcg.software.engineering.trip.share.exceptions.TripException.Reason.TRIP_FORBIDDEN;
import static ufcg.software.engineering.trip.share.exceptions.TripException.Reason.TRIP_NOT_FOUND;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ufcg.software.engineering.trip.share.dto.*;
import ufcg.software.engineering.trip.share.exceptions.AuthException;
import ufcg.software.engineering.trip.share.exceptions.ItineraryException;
import ufcg.software.engineering.trip.share.exceptions.TripException;
import ufcg.software.engineering.trip.share.models.*;
import ufcg.software.engineering.trip.share.repository.*;

@Service
public class ItineraryService {
    private static final int MAX_PAGE_SIZE = 100;

    private final ItineraryRepository itineraryRepository;
    private final TripRepository tripRepository;
    private final UserRepository userRepository;
    private final PlaceRepository placeRepository;

    public ItineraryService(ItineraryRepository itineraryRepository, TripRepository tripRepository,
                            UserRepository userRepository, PlaceRepository placeRepository) {
        this.itineraryRepository = itineraryRepository;
        this.tripRepository = tripRepository;
        this.userRepository = userRepository;
        this.placeRepository = placeRepository;
    }

    @Transactional
    public ItineraryResponse createItinerary(UUID tripId, CreateItineraryRequest request,
                                             AuthenticatedUser identity) {
        Trip trip = ownedTrip(tripId, identity);
        validatePeriod(trip, request.startDate(), request.endDate());
        Place place = findPlace(request.placeId());
        Itinerary itinerary = Itinerary.create(trip, request.name(), request.description(), place,
                request.startDate(), request.endDate());
        return ItineraryResponse.from(itineraryRepository.saveAndFlush(itinerary));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ItinerariesResponse getItineraries(UUID tripId, AuthenticatedUser identity, int page, int size) {
        ownedTrip(tripId, identity);
        if (page < 0 || size < 1) {
            throw new TripException(INVALID_PAGINATION);
        }
        int pageSize = Math.min(size, MAX_PAGE_SIZE);
        long offset = (long) page * pageSize;
        long total = itineraryRepository.countByTripId(tripId);
        List<ItineraryResponse> content = offset < total
                ? itineraryRepository.findByTripIdOrderByStartDateAscNameAscIdAsc(
                        tripId, PageRequest.of(page, pageSize)).stream().map(ItineraryResponse::from).toList()
                : List.of();
        return new ItinerariesResponse(content, page, pageSize, total, (total + pageSize - 1) / pageSize,
                offset + pageSize >= total);
    }

    @Transactional(readOnly = true)
    public ItineraryResponse getItinerary(UUID tripId, UUID itineraryId, AuthenticatedUser identity) {
        ownedTrip(tripId, identity);
        return ItineraryResponse.from(findItinerary(tripId, itineraryId));
    }

    @Transactional
    public ItineraryResponse updateItinerary(UUID tripId, UUID itineraryId, UpdateItineraryRequest request,
                                             AuthenticatedUser identity) {
        Trip trip = ownedTrip(tripId, identity);
        Itinerary itinerary = findItinerary(tripId, itineraryId);
        LocalDate startDate = request.startDate() != null ? request.startDate() : itinerary.getStartDate();
        LocalDate endDate = request.endDate() != null ? request.endDate() : itinerary.getEndDate();
        validatePeriod(trip, startDate, endDate);
        if ((!startDate.equals(itinerary.getStartDate()) || !endDate.equals(itinerary.getEndDate()))
                && itineraryRepository.existsDaysOutsidePeriod(itineraryId, startDate, endDate)) {
            throw new ItineraryException(DAYS_OUTSIDE_PERIOD);
        }
        Place place = findPlace(request.placeId());
        itinerary.update(request.name(), request.description(), place, startDate, endDate);
        return ItineraryResponse.from(itineraryRepository.saveAndFlush(itinerary));
    }

    @Transactional
    public void deleteItinerary(UUID tripId, UUID itineraryId, AuthenticatedUser identity, boolean confirmed) {
        ownedTrip(tripId, identity);
        Itinerary itinerary = findItinerary(tripId, itineraryId);
        if (!confirmed) {
            throw new ItineraryException(CONFIRMATION_REQUIRED);
        }
        itineraryRepository.delete(itinerary);
        itineraryRepository.flush();
    }

    private Trip ownedTrip(UUID tripId, AuthenticatedUser identity) {
        User user = userRepository.findByAuthUuid(identity.uid())
                .orElseThrow(() -> new AuthException(USER_NOT_FOUND));
        if (user.getStatus() == UserStatus.SUSPENDED) {
            throw new AuthException(USER_SUSPENDED);
        }
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new TripException(TRIP_NOT_FOUND));
        if (!trip.getUser().getId().equals(user.getId())) {
            throw new TripException(TRIP_FORBIDDEN);
        }
        return trip;
    }

    private Itinerary findItinerary(UUID tripId, UUID itineraryId) {
        return itineraryRepository.findByIdAndTripId(itineraryId, tripId)
                .orElseThrow(() -> new ItineraryException(ITINERARY_NOT_FOUND));
    }

    private Place findPlace(UUID placeId) {
        return placeId == null ? null : placeRepository.findById(placeId)
                .orElseThrow(() -> new ItineraryException(PLACE_NOT_FOUND));
    }

    private static void validatePeriod(Trip trip, LocalDate startDate, LocalDate endDate) {
        if (endDate.isBefore(startDate)) {
            throw new ItineraryException(INVALID_PERIOD);
        }
        if (startDate.isBefore(trip.getStartDate()) || endDate.isAfter(trip.getEndDate())) {
            throw new ItineraryException(PERIOD_OUTSIDE_TRIP);
        }
    }
}

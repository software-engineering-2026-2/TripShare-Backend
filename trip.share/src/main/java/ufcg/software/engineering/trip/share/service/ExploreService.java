package ufcg.software.engineering.trip.share.service;

import static ufcg.software.engineering.trip.share.exceptions.ExploreException.Reason.DESTINATION_REQUIRED;
import static ufcg.software.engineering.trip.share.exceptions.ExploreException.Reason.INVALID_CATEGORY;
import static ufcg.software.engineering.trip.share.exceptions.ExploreException.Reason.ITINERARY_SELECTION_REQUIRED;
import static ufcg.software.engineering.trip.share.exceptions.ItineraryException.Reason.ITINERARY_NOT_FOUND;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ufcg.software.engineering.trip.share.dto.ExploreCardResponse;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceData;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceSearchQuery;
import ufcg.software.engineering.trip.share.exceptions.ExploreException;
import ufcg.software.engineering.trip.share.exceptions.ItineraryException;
import ufcg.software.engineering.trip.share.models.Interest;
import ufcg.software.engineering.trip.share.models.Itinerary;
import ufcg.software.engineering.trip.share.models.Place;
import ufcg.software.engineering.trip.share.models.Trip;
import ufcg.software.engineering.trip.share.repository.ItineraryRepository;
import ufcg.software.engineering.trip.share.repository.PlaceRepository;
import ufcg.software.engineering.trip.share.service.utils.FoursquareCategoryMapping;

@Service
public class ExploreService {
    private static final Pattern CATEGORY_ID = Pattern.compile("[A-Za-z0-9]+");

    private final TripService tripService;
    private final ItineraryRepository itineraryRepository;
    private final PlaceRepository placeRepository;
    private final ExternalPlaceClient externalPlaceClient;

    public ExploreService(TripService tripService, ItineraryRepository itineraryRepository,
                          PlaceRepository placeRepository, ExternalPlaceClient externalPlaceClient) {
        this.tripService = tripService;
        this.itineraryRepository = itineraryRepository;
        this.placeRepository = placeRepository;
        this.externalPlaceClient = externalPlaceClient;
    }

    @Transactional(readOnly = true)
    public List<ExploreCardResponse> getTripExplore(
            UUID tripId, UUID itineraryId, String category, AuthenticatedUser identity) {
        Trip trip = tripService.ownedTrip(tripId, identity);
        String categoryId = normalizeCategory(category);
        Place destination = resolveDestination(tripId, trip, itineraryId);
        Set<Interest> interests = trip.getInterests();
        Set<String> interestCategories = interests.stream()
                .flatMap(interest -> FoursquareCategoryMapping.categoryIdsForInterest(interest.getCode()).stream())
                .collect(Collectors.toSet());
        List<String> providerCategories = categoryId == null ? interestCategories.stream().sorted().toList()
                : List.of(categoryId);
        ExternalPlaceSearchQuery search = ExternalPlaceSearchQuery.forDestination(destination.getName(),
                destination.getRegion(), destination.getCountryCode(), destination.getLatitude(),
                destination.getLongitude(), null, providerCategories, null);

        List<ExternalPlaceData> results = externalPlaceClient.searchPlaces(search).stream()
                .filter(place -> hasText(place.externalId()) && hasText(place.name()))
                .filter(place -> interests.isEmpty() || matchesSavedInterests(place, interestCategories))
                .limit(ExternalPlaceSearchQuery.MAX_LIMIT)
                .toList();
        if (results.isEmpty()) {
            return List.of();
        }
        return buildCards(tripId, results);
    }

    private Place resolveDestination(UUID tripId, Trip trip, UUID itineraryId) {
        if (itineraryId != null) {
            Place selected = itineraryRepository.findByIdAndTripId(itineraryId, tripId)
                    .orElseThrow(() -> new ItineraryException(ITINERARY_NOT_FOUND)).getPlace();
            if (!isSearchable(selected)) {
                throw new ExploreException(DESTINATION_REQUIRED);
            }
            return selected;
        }
        if (isSearchable(trip.getDestination())) {
            return trip.getDestination();
        }
        List<Place> candidates = itineraryRepository.findWithPlacesByTripId(tripId).stream()
                .map(Itinerary::getPlace)
                .filter(ExploreService::isSearchable)
                .limit(2)
                .toList();
        return switch (candidates.size()) {
            case 0 -> throw new ExploreException(DESTINATION_REQUIRED);
            case 1 -> candidates.get(0);
            default -> throw new ExploreException(ITINERARY_SELECTION_REQUIRED);
        };
    }

    private static boolean isSearchable(Place place) {
        return place != null && ((place.getLatitude() != null && place.getLongitude() != null)
                || (hasText(place.getName()) && hasText(place.getCountryCode())));
    }

    private static String normalizeCategory(String category) {
        if (category == null) {
            return null;
        }
        String normalized = category.strip();
        if (!CATEGORY_ID.matcher(normalized).matches()) {
            throw new ExploreException(INVALID_CATEGORY);
        }
        return normalized;
    }

    private static boolean matchesSavedInterests(ExternalPlaceData place, Set<String> interestCategories) {
        return place.categories() != null && place.categories().stream()
                .filter(Objects::nonNull)
                .map(ExternalPlaceData.Category::id)
                .filter(Objects::nonNull)
                .anyMatch(interestCategories::contains);
    }

    private List<ExploreCardResponse> buildCards(UUID tripId, List<ExternalPlaceData> results) {
        List<String> ids = results.stream().map(ExternalPlaceData::externalId).distinct().toList();
        Map<String, Place> catalog = placeRepository.findBySourceAndExternalIdIn(ExternalPlaceData.SOURCE, ids)
                .stream().collect(Collectors.toMap(Place::getExternalId, Function.identity()));
        Set<String> added = Set.copyOf(placeRepository.findAddedExternalIdsByTrip(tripId, ExternalPlaceData.SOURCE, ids));
        return results.stream().map(place -> ExploreCardResponse.from(
                place, catalog.get(place.externalId()), added.contains(place.externalId()))).toList();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}

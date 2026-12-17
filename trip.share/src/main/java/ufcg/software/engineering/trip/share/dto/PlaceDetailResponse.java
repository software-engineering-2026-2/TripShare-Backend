package ufcg.software.engineering.trip.share.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import ufcg.software.engineering.trip.share.dto.ExploreCardResponse.OpeningHour;
import ufcg.software.engineering.trip.share.models.Place;
import ufcg.software.engineering.trip.share.models.PlaceOpeningHours;
import ufcg.software.engineering.trip.share.models.PlaceType;

public record PlaceDetailResponse(
        UUID placeId,
        String source,
        String externalId,
        String name,
        String category,
        PlaceType placeType,
        String description,
        String address,
        String neighborhood,
        String region,
        String countryCode,
        BigDecimal latitude,
        BigDecimal longitude,
        List<OpeningHour> openingHours,
        boolean openingHoursEstimated,
        Short estimatedDurationMinutes,
        Short priceLevel,
        String photoUrl) {

    public static PlaceDetailResponse from(Place place, List<PlaceOpeningHours> registeredHours) {
        PlaceType type = typeFrom(place.getCategory());
        List<OpeningHour> hours = registeredHours.isEmpty() ? estimatedHours(type) : registeredHours.stream()
                .map(hour -> new OpeningHour(hour.getWeekday(), hour.getOpensAt().toString(),
                        hour.getClosesAt().toString()))
                .toList();
        return new PlaceDetailResponse(place.getId(), place.getSource(), place.getExternalId(), place.getName(),
                place.getCategory(), type, place.getDescription(), place.getAddress(), place.getNeighborhood(),
                place.getRegion(), place.getCountryCode(), place.getLatitude(), place.getLongitude(), hours,
                registeredHours.isEmpty() && !hours.isEmpty(), place.getEstimatedDurationMinutes(),
                place.getPriceLevel(), place.getPhotoUrl());
    }

    public static PlaceDetailResponse from(ExternalPlaceDetails external) {
        PlaceType type = typeFrom(external.category());
        List<OpeningHour> hours = estimatedHours(type);
        return new PlaceDetailResponse(null, external.source(), external.externalId(), external.name(),
                external.category(), type, external.description(), external.address(), external.neighborhood(),
                external.region(), external.countryCode(), external.latitude(), external.longitude(), hours,
                !hours.isEmpty(), null, external.priceLevel(), external.photoUrl());
    }

    private static PlaceType typeFrom(String category) {
        return category == null ? null : PlaceType.fromCategoryNames(List.of(category));
    }

    private static List<OpeningHour> estimatedHours(PlaceType type) {
        return type == null ? List.of() : type.defaultOpeningHours().stream()
                .map(hour -> new OpeningHour(hour.weekday(), hour.opensAt(), hour.closesAt()))
                .toList();
    }
}

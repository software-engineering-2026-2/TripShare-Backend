package ufcg.software.engineering.trip.share.dto;

import java.math.BigDecimal;
import java.util.UUID;
import ufcg.software.engineering.trip.share.models.Place;

public record PlaceResponse(
        UUID id,
        String name,
        String description,
        String address,
        String region,
        String countryCode,
        BigDecimal latitude,
        BigDecimal longitude,
        String source,
        String externalId,
        String category,
        String neighborhood,
        String photoUrl,
        Short priceLevel,
        Short estimatedDurationMinutes) {

    public static PlaceResponse from(Place place) {
        return new PlaceResponse(
                place.getId(), place.getName(), place.getDescription(), place.getAddress(), place.getRegion(),
                place.getCountryCode(), place.getLatitude(), place.getLongitude(), place.getSource(),
                place.getExternalId(), place.getCategory(), place.getNeighborhood(), place.getPhotoUrl(),
                place.getPriceLevel(), place.getEstimatedDurationMinutes());
    }
}

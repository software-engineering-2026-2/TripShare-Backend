package ufcg.software.engineering.trip.share.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Provider details normalized consistently for catalog imports and read-only lookups. */
public record ExternalPlaceDetails(
        String source, String externalId, String name, String description, String address,
        String region, String countryCode, BigDecimal latitude, BigDecimal longitude,
        String sourceUrl, String category, String neighborhood, String photoUrl, Short priceLevel) {

    public static ExternalPlaceDetails from(ExternalPlaceData place) {
        var location = place.location();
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
        return new ExternalPlaceDetails(place.source(), place.externalId(), place.name().strip(), place.description(),
                address, location == null ? null : location.region(), countryCode(location == null ? null : location.country()),
                latitude, longitude, place.sourceUrl(), category, neighborhood, photo, price);
    }

    private static String countryCode(String country) {
        String normalized = country == null ? "" : country.strip().toUpperCase(Locale.ROOT);
        return normalized.matches("[A-Z]{2}") ? normalized : null;
    }
}

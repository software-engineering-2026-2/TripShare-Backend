package ufcg.software.engineering.trip.share.dto;

import java.util.List;
import java.util.Objects;
import ufcg.software.engineering.trip.share.models.Place;
import ufcg.software.engineering.trip.share.models.PlaceType;

public record ExploreCardResponse(
        String source,
        String externalId,
        String name,
        List<Category> categories,
        PlaceType placeType,
        String neighborhood,
        String photoUrl,
        List<OpeningHour> openingHours,
        String openingHoursDisplay,
        boolean openingHoursEstimated,
        Short estimatedDurationMinutes,
        boolean alreadyAdded) {

    public static ExploreCardResponse from(ExternalPlaceData external, Place catalog, boolean alreadyAdded) {
        List<ExternalPlaceData.Category> providerCategories = external.categories() == null ? List.of()
                : external.categories().stream().filter(Objects::nonNull).toList();
        List<Category> categories = providerCategories.stream()
                .filter(category -> presentText(category.id()) != null)
                .map(category -> new Category(category.id(), presentText(category.name())))
                .toList();
        // The search does not request provider hours or photos (premium fields), so hours are the type's estimate.
        PlaceType placeType = PlaceType.fromCategoryNames(
                providerCategories.stream().map(ExternalPlaceData.Category::name).toList());
        List<OpeningHour> hours = placeType == null ? List.of() : placeType.defaultOpeningHours().stream()
                .map(hour -> new OpeningHour(hour.weekday(), hour.opensAt(), hour.closesAt()))
                .toList();
        String neighborhood = external.location() == null || external.location().neighborhood() == null ? null
                : external.location().neighborhood().stream().map(ExploreCardResponse::presentText)
                        .filter(Objects::nonNull).findFirst().orElse(null);
        String photo = null;
        if (catalog != null) {
            if (neighborhood == null) {
                neighborhood = presentText(catalog.getNeighborhood());
            }
            photo = presentText(catalog.getPhotoUrl());
        }
        return new ExploreCardResponse(external.source(), external.externalId(), external.name(), categories,
                placeType, neighborhood, photo, hours, null, !hours.isEmpty(),
                catalog == null ? null : catalog.getEstimatedDurationMinutes(), alreadyAdded);
    }

    private static String presentText(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    public record Category(String id, String name) {
    }

    public record OpeningHour(int weekday, String opensAt, String closesAt) {
    }
}

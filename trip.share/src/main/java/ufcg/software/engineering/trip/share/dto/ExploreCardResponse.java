package ufcg.software.engineering.trip.share.dto;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import ufcg.software.engineering.trip.share.models.Place;

public record ExploreCardResponse(
        String source,
        String externalId,
        String name,
        List<Category> categories,
        String neighborhood,
        String photoUrl,
        List<OpeningHour> openingHours,
        String openingHoursDisplay,
        Short estimatedDurationMinutes,
        boolean alreadyAdded) {

    private static final Pattern TIME = Pattern.compile("(?:[01][0-9]|2[0-3]):?[0-5][0-9]|24:?00");

    public static ExploreCardResponse from(ExternalPlaceData external, Place catalog, boolean alreadyAdded) {
        List<Category> categories = external.categories() == null ? List.of() : external.categories().stream()
                .filter(Objects::nonNull)
                .filter(category -> presentText(category.id()) != null)
                .map(category -> new Category(category.id(), presentText(category.name())))
                .toList();
        List<OpeningHour> hours = external.hours() == null || external.hours().regular() == null ? List.of()
                : external.hours().regular().stream().map(ExploreCardResponse::toOpeningHour)
                        .filter(Objects::nonNull).toList();
        String neighborhood = external.location() == null || external.location().neighborhood() == null ? null
                : external.location().neighborhood().stream().map(ExploreCardResponse::presentText)
                        .filter(Objects::nonNull).findFirst().orElse(null);
        String photo = external.photos() == null ? null : external.photos().stream()
                .filter(Objects::nonNull)
                .filter(item -> presentText(item.prefix()) != null && presentText(item.suffix()) != null)
                .map(ExternalPlaceData.Photo::url)
                .findFirst().orElse(null);
        if (catalog != null) {
            if (neighborhood == null) {
                neighborhood = presentText(catalog.getNeighborhood());
            }
            if (photo == null) {
                photo = presentText(catalog.getPhotoUrl());
            }
        }
        return new ExploreCardResponse(external.source(), external.externalId(), external.name(), categories,
                neighborhood, photo, hours, external.hours() == null ? null : presentText(external.hours().display()),
                catalog == null ? null : catalog.getEstimatedDurationMinutes(), alreadyAdded);
    }

    private static OpeningHour toOpeningHour(ExternalPlaceData.RegularHour hour) {
        if (hour == null || hour.day() == null || hour.day() < 1 || hour.day() > 7) {
            return null;
        }
        String open = formatTime(hour.open());
        String close = formatTime(hour.close());
        return open == null || close == null ? null : new OpeningHour(hour.day(), open, close);
    }

    private static String formatTime(String time) {
        if (time == null || !TIME.matcher(time).matches()) {
            return null;
        }
        return time.length() == 4 ? time.substring(0, 2) + ":" + time.substring(2) : time;
    }

    private static String presentText(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    public record Category(String id, String name) {
    }

    public record OpeningHour(int weekday, String opensAt, String closesAt) {
    }
}

package ufcg.software.engineering.trip.share.models;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * Establishment type inferred from provider category names, with standard business hours used as an estimate.
 * Constants are declared in matching order: more specific names come before generic ones
 * (for example, "Fast Food Restaurant" is a snack bar and "Beer Garden" is a bar, not a park).
 */
public enum PlaceType {
    WINERY(hours(2, 7, "10:00", "17:00"), "winery", "vineyard"),
    MUSEUM(hours(2, 7, "09:00", "17:00"), "museum"),
    CULTURAL_CENTER(hours(2, 7, "10:00", "18:00"), "art gallery", "cultural center"),
    VENUE(hours(1, 7, "14:00", "23:00"), "theater", "theatre", "concert hall", "music venue", "opera house"),
    RELIGIOUS(hours(1, 7, "07:00", "18:00"), "church", "cathedral", "temple", "monastery"),
    BEACH(hours(1, 7, "06:00", "18:00"), "beach"),
    NATURE(hours(1, 7, "06:00", "17:00"),
            "trail", "nature preserve", "mountain", "lake", "waterfall", "other great outdoors"),
    SNACK_BAR(hours(1, 7, "10:00", "22:00"), "fast food", "burger", "hot dog", "sandwich", "snack place",
            "tapiocaria", "empada", "food truck", "food court"),
    BAR(hours(1, 7, "17:00", "24:00"), "bar", "beer garden", "brewery", "pub"),
    PARK(hours(1, 7, "06:00", "18:00"), "park", "plaza", "garden", "zoo"),
    LANDMARK(hours(1, 7, "08:00", "18:00"),
            "historic", "monument", "scenic lookout", "sculpture", "public art"),
    SHOPPING_MALL(join(hours(1, 6, "10:00", "22:00"), hours(7, 7, "14:00", "20:00")),
            "shopping mall"),
    MARKET(join(hours(1, 6, "07:00", "18:00"), hours(7, 7, "07:00", "13:00")), "market"),
    RESTAURANT(hours(1, 7, "11:00", "23:00"),
            "restaurant", "pizzeria", "churrascaria", "steakhouse", "buffet", "diner"),
    CAFE(hours(1, 7, "07:00", "19:00"), "café", "cafe", "coffee"),
    BAKERY(hours(1, 7, "06:00", "20:00"), "bakery", "pastry"),
    DESSERT(hours(1, 7, "10:00", "22:00"), "dessert", "ice cream", "chocolate", "candy"),
    STORE(join(hours(1, 5, "09:00", "18:00"), hours(6, 6, "09:00", "13:00")),
            "store", "shop", "retail");

    private final List<OpeningHours> defaultOpeningHours;
    private final Pattern namePattern;

    PlaceType(List<OpeningHours> defaultOpeningHours, String... keywords) {
        this.defaultOpeningHours = List.copyOf(defaultOpeningHours);
        this.namePattern = Pattern.compile("\\b(?:" + String.join("|", Arrays.stream(keywords).map(Pattern::quote)
                .toList()) + ")\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    }

    /** Returns the type of the first category name that matches a known type, or {@code null}. */
    public static PlaceType fromCategoryNames(List<String> categoryNames) {
        return categoryNames.stream()
                .filter(Objects::nonNull)
                .map(name -> Arrays.stream(values()).filter(type -> type.namePattern.matcher(name).find())
                        .findFirst().orElse(null))
                .filter(Objects::nonNull)
                .findFirst().orElse(null);
    }

    public List<OpeningHours> defaultOpeningHours() {
        return defaultOpeningHours;
    }

    /** Weekly interval: weekday 1 = Monday ... 7 = Sunday; times in HH:mm. */
    public record OpeningHours(int weekday, String opensAt, String closesAt) {
    }

    private static List<OpeningHours> hours(int firstWeekday, int lastWeekday, String opensAt, String closesAt) {
        return IntStream.rangeClosed(firstWeekday, lastWeekday)
                .mapToObj(day -> new OpeningHours(day, opensAt, closesAt)).toList();
    }

    @SafeVarargs
    private static List<OpeningHours> join(List<OpeningHours>... groups) {
        List<OpeningHours> joined = new ArrayList<>();
        Arrays.stream(groups).forEach(joined::addAll);
        return joined;
    }
}

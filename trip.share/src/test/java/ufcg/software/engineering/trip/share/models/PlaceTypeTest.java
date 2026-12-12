package ufcg.software.engineering.trip.share.models;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ufcg.software.engineering.trip.share.models.PlaceType.OpeningHours;

class PlaceTypeTest {

    @ParameterizedTest
    @CsvSource({
            "Northeastern Brazilian Restaurant, RESTAURANT",
            "Pizzeria, RESTAURANT",
            "Fast Food Restaurant, SNACK_BAR",
            "Tapiocaria, SNACK_BAR",
            "Beer Garden, BAR",
            "Cocktail Bar, BAR",
            "Café, CAFE",
            "Coffee Shop, CAFE",
            "Pastry Shop, BAKERY",
            "Ice Cream Parlor, DESSERT",
            "Chocolate Store, DESSERT",
            "Art Museum, MUSEUM",
            "Art Gallery, CULTURAL_CENTER",
            "Movie Theater, VENUE",
            "Church, RELIGIOUS",
            "Historic and Protected Site, LANDMARK",
            "Botanical Garden, PARK",
            "Pedestrian Plaza, PARK",
            "Beach, BEACH",
            "Other Great Outdoors, NATURE",
            "Winery, WINERY",
            "Shopping Mall, SHOPPING_MALL",
            "Farmers Market, MARKET",
            "Arts and Crafts Store, STORE",
            "Sporting Goods Retail, STORE"
    })
    void fromCategoryNames_withKnownCategory_returnsType(String categoryName, PlaceType expected) {
        assertThat(PlaceType.fromCategoryNames(List.of(categoryName))).isEqualTo(expected);
    }

    @Test
    void fromCategoryNames_withPartialWords_doesNotMatch() {
        assertThat(PlaceType.fromCategoryNames(List.of("Barbershop", "Parking", "Supermarket"))).isNull();
    }

    @Test
    void fromCategoryNames_usesFirstRecognizedCategory() {
        assertThat(PlaceType.fromCategoryNames(Arrays.asList(null, "Doctor's Office", "Lake", "Arts and Entertainment")))
                .isEqualTo(PlaceType.NATURE);
        assertThat(PlaceType.fromCategoryNames(List.of())).isNull();
    }

    @Test
    void defaultOpeningHours_followTheTypeSchedule() {
        assertThat(PlaceType.RESTAURANT.defaultOpeningHours()).hasSize(7)
                .allMatch(hour -> hour.opensAt().equals("11:00") && hour.closesAt().equals("23:00"));
        assertThat(PlaceType.MUSEUM.defaultOpeningHours()).extracting(OpeningHours::weekday)
                .containsExactly(2, 3, 4, 5, 6, 7);
        assertThat(PlaceType.STORE.defaultOpeningHours()).containsExactly(
                new OpeningHours(1, "09:00", "18:00"), new OpeningHours(2, "09:00", "18:00"),
                new OpeningHours(3, "09:00", "18:00"), new OpeningHours(4, "09:00", "18:00"),
                new OpeningHours(5, "09:00", "18:00"), new OpeningHours(6, "09:00", "13:00"));
        assertThat(PlaceType.SHOPPING_MALL.defaultOpeningHours()).last()
                .isEqualTo(new OpeningHours(7, "14:00", "20:00"));
    }
}

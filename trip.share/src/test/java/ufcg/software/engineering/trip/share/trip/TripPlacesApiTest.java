package ufcg.software.engineering.trip.share.trip;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import ufcg.software.engineering.trip.share.models.Place;
import ufcg.software.engineering.trip.share.repository.PlaceRepository;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.FirebaseTokenService;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:trip-places-api;DB_CLOSE_DELAY=-1;NON_KEYWORDS=DAY")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TripPlacesApiTest {
    private static final LocalDate START = LocalDate.of(2027, 1, 10);

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlaceRepository placeRepository;
    @MockitoBean private FirebaseTokenService tokenService;

    @BeforeEach
    void prepare() throws Exception {
        jdbc.update("DELETE FROM activities");
        jdbc.update("DELETE FROM itinerary_days");
        jdbc.update("DELETE FROM itineraries");
        jdbc.update("DELETE FROM places");
        jdbc.update("DELETE FROM trips");
        jdbc.update("DELETE FROM users");
        jdbc.update("DELETE FROM auth");

        when(tokenService.validate("valid-token"))
                .thenReturn(new AuthenticatedUser("firebase-uid", "user@example.invalid"));
        when(tokenService.validate("other-token"))
                .thenReturn(new AuthenticatedUser("other-uid", "other@example.invalid"));
        when(tokenService.validate("suspended-token"))
                .thenReturn(new AuthenticatedUser("suspended-uid", "suspended@example.invalid"));

        register("valid-token", "firebase-uid", "traveler");
        register("other-token", "other-uid", "other");
        register("suspended-token", "suspended-uid", "suspended");
    }

    private void register(String token, String uid, String username) throws Exception {
        mvc.perform(post("/auth/register")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uuid":"%s","username":"%s","name":"Test User",
                                 "termsOfUseVersion":"1.0","privacyPolicyVersion":"1.0"}
                                """.formatted(uid, username)))
                .andExpect(status().isCreated());
    }

    private UUID createTrip(String token) throws Exception {
        String body = mvc.perform(post("/trips")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Rio","startDate":"2027-01-10","endDate":"2027-01-12"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1"));
    }

    private Place savePlace(String name) {
        return placeRepository.saveAndFlush(Place.create(name, "DEMO"));
    }

    private UUID insertItinerary(UUID tripId) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO itineraries (id, trip_id, name, start_date, end_date, created_at, updated_at)
                VALUES (?, ?, 'Parada', ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, tripId, START, START.plusDays(2));
        return id;
    }

    private void insertActivity(UUID itineraryId, Place place) {
        UUID dayId = jdbc.queryForObject("""
                SELECT d.id FROM itinerary_days d JOIN itineraries i ON i.trip_id = d.trip_id
                WHERE i.id = ? AND d.day = ?
                """, UUID.class, itineraryId, START);
        jdbc.update("""
                INSERT INTO activities (id, itinerary_day_id, place_id, name, starts_at, duration_minutes,
                                        created_at, updated_at)
                VALUES (?, ?, ?, 'Atividade', '10:00', 60, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, UUID.randomUUID(), dayId, place.getId());
    }

    private ResultActions getPlaces(String token, UUID tripId, String query) throws Exception {
        return mvc.perform(get("/trips/" + tripId + "/places" + query)
                .header("Authorization", "Bearer " + token));
    }

    @Test
    void getPlaces_defaultPagination_shouldReturnPlacesOfActivitiesOrderedByName() throws Exception {
        UUID tripId = createTrip("valid-token");
        Place sparse = savePlace("Beta Park");
        Place rich = savePlace("Alpha Museum");
        jdbc.update("""
                UPDATE places SET description = ?, address = ?, region = ?, country_code = ?,
                    latitude = ?, longitude = ?, source = 'FOURSQUARE', external_id = 'museum-id',
                    category = 'Museum', neighborhood = 'Centro', photo_url = 'https://example.invalid/museum.jpg',
                    price_level = 3, estimated_duration_minutes = 45
                WHERE id = ?
                """, "Ponto turístico", "Rua Exemplo, 100", "Rio de Janeiro", "BR",
                new BigDecimal("12.345678"), new BigDecimal("-54.123456"), rich.getId());
        UUID itineraryId = insertItinerary(tripId);
        insertActivity(itineraryId, sparse);
        insertActivity(itineraryId, rich);

        getPlaces("valid-token", tripId, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(rich.getId().toString()))
                .andExpect(jsonPath("$.content[0].name").value("Alpha Museum"))
                .andExpect(jsonPath("$.content[0].description").value("Ponto turístico"))
                .andExpect(jsonPath("$.content[0].address").value("Rua Exemplo, 100"))
                .andExpect(jsonPath("$.content[0].region").value("Rio de Janeiro"))
                .andExpect(jsonPath("$.content[0].countryCode").value("BR"))
                .andExpect(jsonPath("$.content[0].latitude").value(12.345678))
                .andExpect(jsonPath("$.content[0].longitude").value(-54.123456))
                .andExpect(jsonPath("$.content[0].source").value("FOURSQUARE"))
                .andExpect(jsonPath("$.content[0].externalId").value("museum-id"))
                .andExpect(jsonPath("$.content[0].category").value("Museum"))
                .andExpect(jsonPath("$.content[0].neighborhood").value("Centro"))
                .andExpect(jsonPath("$.content[0].photoUrl").value("https://example.invalid/museum.jpg"))
                .andExpect(jsonPath("$.content[0].priceLevel").value(3))
                .andExpect(jsonPath("$.content[0].estimatedDurationMinutes").value(45))
                .andExpect(jsonPath("$.content[0].openingHours").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.content[1].id").value(sparse.getId().toString()))
                .andExpect(jsonPath("$.content[1].address").isEmpty())
                .andExpect(jsonPath("$.content[1].source").value("DEMO"))
                .andExpect(jsonPath("$.content[1].externalId").value(nullValue()))
                .andExpect(jsonPath("$.content[1].priceLevel").value(nullValue()))
                .andExpect(jsonPath("$.content[1].latitude").isEmpty())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void getPlaces_placeUsedSeveralTimes_shouldAppearOnce() throws Exception {
        UUID tripId = createTrip("valid-token");
        Place place = savePlace("Alpha");
        UUID itineraryId = insertItinerary(tripId);
        insertActivity(itineraryId, place);
        insertActivity(itineraryId, place);

        getPlaces("valid-token", tripId, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void getPlaces_shouldExcludeUnusedPlacesAndOtherTrips() throws Exception {
        UUID tripId = createTrip("valid-token");
        UUID otherTripId = createTrip("other-token");
        Place used = savePlace("Used");
        savePlace("Unused");
        Place otherTripPlace = savePlace("Other trip");
        insertActivity(insertItinerary(tripId), used);
        insertActivity(insertItinerary(otherTripId), otherTripPlace);

        getPlaces("valid-token", tripId, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Used"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void getPlaces_secondPage_shouldRespectPageAndSize() throws Exception {
        UUID tripId = createTrip("valid-token");
        UUID itineraryId = insertItinerary(tripId);
        insertActivity(itineraryId, savePlace("Alpha"));
        insertActivity(itineraryId, savePlace("Beta"));
        Place gamma = savePlace("Gamma");
        insertActivity(itineraryId, gamma);

        getPlaces("valid-token", tripId, "?page=1&size=2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(gamma.getId().toString()))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void getPlaces_tripWithoutPlaces_shouldReturn200WithEmptyContent() throws Exception {
        UUID tripId = createTrip("valid-token");

        getPlaces("valid-token", tripId, "?page=2&size=10")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void getPlaces_sizeAboveLimit_shouldClampTo100() throws Exception {
        UUID tripId = createTrip("valid-token");
        insertActivity(insertItinerary(tripId), savePlace("Alpha"));

        getPlaces("valid-token", tripId, "?size=500")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void getPlaces_unknownTrip_shouldReturn404() throws Exception {
        getPlaces("valid-token", UUID.randomUUID(), "")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Trip not found"));
    }

    @Test
    void getPlaces_otherOwner_shouldReturn403() throws Exception {
        UUID tripId = createTrip("valid-token");

        getPlaces("other-token", tripId, "")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You do not own this trip"));
    }

    @Test
    void getPlaces_suspendedUser_shouldReturn403() throws Exception {
        UUID tripId = createTrip("suspended-token");
        jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE username = 'suspended'");

        getPlaces("suspended-token", tripId, "")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("User is suspended"));
    }

    @Test
    void getPlaces_invalidPagination_shouldReturn400() throws Exception {
        UUID tripId = createTrip("valid-token");

        getPlaces("valid-token", tripId, "?page=-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid pagination parameters"));
        getPlaces("valid-token", tripId, "?size=0")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid pagination parameters"));
    }

    @Test
    void getPlaces_withoutToken_shouldReturn401() throws Exception {
        UUID tripId = createTrip("valid-token");

        mvc.perform(get("/trips/" + tripId + "/places"))
                .andExpect(status().isUnauthorized());
    }
}

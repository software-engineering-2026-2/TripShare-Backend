package ufcg.software.engineering.trip.share.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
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
import ufcg.software.engineering.trip.share.dto.ExternalPlaceData;
import ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.ExternalPlaceClient;
import ufcg.software.engineering.trip.share.service.FirebaseTokenService;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:place-details-api;DB_CLOSE_DELAY=-1;NON_KEYWORDS=DAY")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlaceDetailsApiTest {
    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private FirebaseTokenService tokens;
    @MockitoBean private ExternalPlaceClient provider;

    @BeforeEach
    void prepare() throws Exception {
        jdbc.update("DELETE FROM place_opening_hours");
        jdbc.update("DELETE FROM places");
        jdbc.update("DELETE FROM users");
        jdbc.update("DELETE FROM auth");
        when(tokens.validate("valid-token"))
                .thenReturn(new AuthenticatedUser("firebase-uid", "user@example.invalid"));
        mvc.perform(post("/auth/register").header("Authorization", "Bearer valid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uuid":"firebase-uid","username":"traveler","name":"Test User",
                                 "termsOfUseVersion":"1.0","privacyPolicyVersion":"1.0"}
                                """))
                .andExpect(status().isCreated());
    }

    @Test
    void catalogHoursShouldTakePrecedenceAndBeSorted() throws Exception {
        UUID id = insertPlace("FOURSQUARE", "museum-id", "Museum");
        jdbc.update("""
                INSERT INTO place_opening_hours (id, place_id, weekday, opens_at, closes_at)
                VALUES (?, ?, 2, '13:00', '17:00'), (?, ?, 3, '20:00', '02:00'), (?, ?, 2, '10:00', '12:00')
                """, UUID.randomUUID(), id, UUID.randomUUID(), id, UUID.randomUUID(), id);
        jdbc.update("UPDATE places SET estimated_duration_minutes = 45, price_level = 2 WHERE id = ?", id);

        detail("/places/" + id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placeId").value(id.toString()))
                .andExpect(jsonPath("$.placeType").value("MUSEUM"))
                .andExpect(jsonPath("$.openingHoursEstimated").value(false))
                .andExpect(jsonPath("$.openingHours.length()").value(3))
                .andExpect(jsonPath("$.openingHours[0].weekday").value(2))
                .andExpect(jsonPath("$.openingHours[0].opensAt").value("10:00"))
                .andExpect(jsonPath("$.openingHours[1].opensAt").value("13:00"))
                .andExpect(jsonPath("$.openingHours[2].weekday").value(3))
                .andExpect(jsonPath("$.openingHours[2].closesAt").value("02:00"))
                .andExpect(jsonPath("$.estimatedDurationMinutes").value(45))
                .andExpect(jsonPath("$.priceLevel").value(2));
        detail("/places/external/FOURSQUARE/museum-id")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placeId").value(id.toString()))
                .andExpect(jsonPath("$.openingHoursEstimated").value(false));
        verifyNoInteractions(provider);
    }

    @Test
    void missingOptionalDataShouldRemainNullAndDefaultHoursShouldBeMarked() throws Exception {
        UUID museum = insertPlace("DEMO", null, "Museum");
        UUID unknown = insertPlace("DEMO", null, null);
        detail("/places/" + museum)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openingHoursEstimated").value(true))
                .andExpect(jsonPath("$.openingHours[0].weekday").value(2))
                .andExpect(jsonPath("$.openingHours[0].opensAt").value("09:00"))
                .andExpect(jsonPath("$.openingHours[0].closesAt").value("17:00"));
        detail("/places/" + unknown)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("DEMO"))
                .andExpect(jsonPath("$.openingHours").isEmpty())
                .andExpect(jsonPath("$.openingHoursEstimated").value(false))
                .andExpect(jsonPath("$.externalId").value(nullValue()))
                .andExpect(jsonPath("$.placeType").value(nullValue()))
                .andExpect(jsonPath("$.description").value(nullValue()))
                .andExpect(jsonPath("$.estimatedDurationMinutes").value(nullValue()))
                .andExpect(jsonPath("$.priceLevel").value(nullValue()))
                .andExpect(jsonPath("$.photoUrl").value(nullValue()));
        verifyNoInteractions(provider);
    }

    @Test
    void externalResultShouldUseNormalizedFieldsWithoutImporting() throws Exception {
        String externalId = "museum-1";
        var place = new ExternalPlaceData(externalId, " Museu ", null, new BigDecimal("-7.23"),
                new BigDecimal("-35.88"),
                new ExternalPlaceData.Location("Rua Exemplo", null, "PB", null, " br ", List.of(" ", "Centro"), ""),
                List.of(new ExternalPlaceData.Category("1", "Museum", null, null)),
                List.of(new ExternalPlaceData.Photo("photo", "https://example.invalid/", "/museum.jpg", 640, 480)),
                2, null, null, null, "/places/museum-1", null);
        when(provider.findByExternalId(externalId)).thenReturn(Optional.of(place));

        detail("/places/external/FOURSQUARE/" + externalId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placeId").value(nullValue()))
                .andExpect(jsonPath("$.source").value("FOURSQUARE"))
                .andExpect(jsonPath("$.externalId").value(externalId))
                .andExpect(jsonPath("$.name").value("Museu"))
                .andExpect(jsonPath("$.category").value("Museum"))
                .andExpect(jsonPath("$.address").value("Rua Exemplo"))
                .andExpect(jsonPath("$.neighborhood").value("Centro"))
                .andExpect(jsonPath("$.countryCode").value("BR"))
                .andExpect(jsonPath("$.latitude").value(-7.23))
                .andExpect(jsonPath("$.longitude").value(-35.88))
                .andExpect(jsonPath("$.openingHoursEstimated").value(true))
                .andExpect(jsonPath("$.priceLevel").value(2))
                .andExpect(jsonPath("$.photoUrl").value("https://example.invalid/640x480/museum.jpg"))
                .andExpect(jsonPath("$.estimatedDurationMinutes").value(nullValue()))
                .andExpect(jsonPath("$.sourceUrl").doesNotHaveJsonPath());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM places", Integer.class)).isZero();
    }

    @Test
    void identifiersAndExternalFailuresShouldHaveDistinctErrors() throws Exception {
        when(provider.findByExternalId("unknown")).thenReturn(Optional.empty());
        when(provider.findByExternalId("unavailable")).thenThrow(
                new ExternalPlaceException(ExternalPlaceException.Reason.SOURCE_UNAVAILABLE));
        detail("/places/1-1-1-1-1").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid place ID"));
        detail("/places/" + UUID.randomUUID()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Place not found"));
        detail("/places/external/foursquare/museum").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unsupported place source"));
        detail("/places/external/FOURSQUARE/" + "x".repeat(129)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid external place ID"));
        detail("/places/external/FOURSQUARE/invalid!").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid external place ID"));
        detail("/places/external/FOURSQUARE/unknown").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Place not found"));
        detail("/places/external/FOURSQUARE/unavailable").andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("External place source unavailable"));
    }

    @Test
    void bothRoutesShouldRequireAnActiveProfile() throws Exception {
        when(tokens.validate("missing-token"))
                .thenReturn(new AuthenticatedUser("missing-uid", "missing@example.invalid"));
        jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE username = 'traveler'");

        for (String path : List.of("/places/" + UUID.randomUUID(), "/places/external/FOURSQUARE/museum")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", "Bearer missing-token")).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("User profile not found"));
            detail(path).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("User is suspended"));
        }
        verifyNoInteractions(provider);
    }

    private UUID insertPlace(String source, String externalId, String category) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO places (id, source, external_id, category, name, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'Museu', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, source, externalId, category);
        return id;
    }

    private ResultActions detail(String path) throws Exception {
        return mvc.perform(get(path).header("Authorization", "Bearer valid-token"));
    }
}

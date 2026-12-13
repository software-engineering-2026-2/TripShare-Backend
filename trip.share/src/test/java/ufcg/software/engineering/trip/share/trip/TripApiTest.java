package ufcg.software.engineering.trip.share.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.FirebaseTokenService;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:trip-api;DB_CLOSE_DELAY=-1;NON_KEYWORDS=DAY")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TripApiTest {
    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private FirebaseTokenService tokenService;

    @BeforeEach
    void prepare() throws Exception {
        jdbc.update("DELETE FROM activities");
        jdbc.update("DELETE FROM itinerary_days");
        jdbc.update("DELETE FROM itineraries");
        jdbc.update("DELETE FROM trips");
        jdbc.update("DELETE FROM users");
        jdbc.update("DELETE FROM auth");

        when(tokenService.validate("valid-token"))
                .thenReturn(new AuthenticatedUser("firebase-uid", "user@example.invalid"));
        mvc.perform(post("/auth/register")
                        .header("Authorization", "Bearer valid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uuid":"firebase-uid","username":"traveler","name":"Test User",
                                 "termsOfUseVersion":"1.0","privacyPolicyVersion":"1.0"}
                                """))
                .andExpect(status().isCreated());
    }

    private ResultActions postTrip(String token, String body) throws Exception {
        return mvc.perform(post("/trips")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions postTrip(String body) throws Exception {
        return postTrip("valid-token", body);
    }

    private ResultActions patchTrip(UUID tripId, String body) throws Exception {
        return mvc.perform(patch("/trips/" + tripId)
                .header("Authorization", "Bearer valid-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private UUID createTrip(String startDate, String endDate) throws Exception {
        postTrip("""
                {"name":"Viagem","startDate":"%s","endDate":"%s"}
                """.formatted(startDate, endDate)).andExpect(status().isCreated());
        return jdbc.queryForObject("SELECT id FROM trips", UUID.class);
    }

    private UUID insertItinerary(UUID tripId, String name, String startDate, String endDate) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO itineraries (id, trip_id, name, start_date, end_date, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, tripId, name, LocalDate.parse(startDate), LocalDate.parse(endDate));
        return id;
    }

    private int countTrips() {
        return jdbc.queryForObject("SELECT count(*) FROM trips", Integer.class);
    }

    @Test
    void createTrip_validPeriod_shouldReturn201WithDurationAndTrimmedFields() throws Exception {
        UUID expectedUserId = jdbc.queryForObject(
                "SELECT id FROM users WHERE username = 'traveler'", UUID.class);

        postTrip("""
                {
                  "name": "  Férias no Rio  ",
                  "origin": "  Campina Grande  ",
                  "startDate": "2027-01-10",
                  "endDate": "2027-01-14"
                }
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.userId").value(expectedUserId.toString()))
                .andExpect(jsonPath("$.name").value("Férias no Rio"))
                .andExpect(jsonPath("$.origin").value("Campina Grande"))
                .andExpect(jsonPath("$.startDate").value("2027-01-10"))
                .andExpect(jsonPath("$.endDate").value("2027-01-14"))
                .andExpect(jsonPath("$.durationDays").value(5))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty());

        assertThat(countTrips()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT name FROM trips", String.class)).isEqualTo("Férias no Rio");
        assertThat(jdbc.queryForObject("SELECT user_id FROM trips", UUID.class)).isEqualTo(expectedUserId);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM itineraries", Integer.class)).isZero();
    }

    @Test
    void createTrip_sameStartAndEndDate_shouldReturnDurationOfOneDay() throws Exception {
        postTrip("""
                {"name":"Bate e volta","startDate":"2027-05-01","endDate":"2027-05-01"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.durationDays").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\"origin\":null,", "\"origin\":\"   \","})
    void createTrip_withoutOrigin_shouldStoreNull(String origin) throws Exception {
        postTrip("""
                {%s"name":"Viagem","startDate":"2027-01-10","endDate":"2027-01-12"}
                """.formatted(origin))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.origin").isEmpty());

        assertThat(jdbc.queryForObject("SELECT origin FROM trips", String.class)).isNull();
    }

    @Test
    void createTrip_endDateBeforeStartDate_shouldReturn400WithoutSaving() throws Exception {
        postTrip("""
                {"name":"Viagem inválida","startDate":"2027-01-15","endDate":"2027-01-10"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("End date cannot be before start date"));

        assertThat(countTrips()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"startDate":"2027-01-10","endDate":"2027-01-12"}
            """,
            """
            {"name":"   ","startDate":"2027-01-10","endDate":"2027-01-12"}
            """,
            """
            {"name":"Viagem","endDate":"2027-01-12"}
            """,
            """
            {"name":"Viagem","startDate":"2027-01-10"}
            """,
            """
            {"name":"Viagem","startDate":"invalid-date","endDate":"2027-01-12"}
            """,
            """
            {"name":"Viagem","durationDays":3}
            """
    })
    void createTrip_missingOrMalformedRequiredFields_shouldReturn400(String invalidBody) throws Exception {
        postTrip(invalidBody)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid request body"));

        assertThat(countTrips()).isZero();
    }

    @Test
    void createTrip_tooLongNameOrOrigin_shouldReturn400() throws Exception {
        String longText = "x".repeat(121);
        postTrip("""
                {"name":"%s","startDate":"2027-01-10","endDate":"2027-01-12"}
                """.formatted(longText))
                .andExpect(status().isBadRequest());
        postTrip("""
                {"name":"Viagem","origin":"%s","startDate":"2027-01-10","endDate":"2027-01-12"}
                """.formatted(longText))
                .andExpect(status().isBadRequest());

        assertThat(countTrips()).isZero();
    }

    @Test
    void createTrip_withoutToken_shouldReturn401() throws Exception {
        mvc.perform(post("/trips")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Viagem","startDate":"2027-01-10","endDate":"2027-01-12"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createTrip_unregisteredUser_shouldReturn404() throws Exception {
        when(tokenService.validate("unregistered-token"))
                .thenReturn(new AuthenticatedUser("unknown-uid", "unknown@example.invalid"));

        postTrip("unregistered-token", """
                {"name":"Viagem","startDate":"2027-01-10","endDate":"2027-01-12"}
                """)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("User profile not found"));
    }

    @Test
    void createTrip_suspendedUser_shouldReturn403() throws Exception {
        jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE username = 'traveler'");

        postTrip("""
                {"name":"Viagem","startDate":"2027-01-10","endDate":"2027-01-12"}
                """)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("User is suspended"));

        assertThat(countTrips()).isZero();
    }

    @Test
    void patchTrip_updatesNameAndKeepsOtherFields() throws Exception {
        UUID tripId = createTrip("2026-11-10", "2026-11-12");

        patchTrip(tripId, "{\"name\":\"  Nome novo  \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(tripId.toString()))
                .andExpect(jsonPath("$.name").value("Nome novo"))
                .andExpect(jsonPath("$.startDate").value("2026-11-10"))
                .andExpect(jsonPath("$.endDate").value("2026-11-12"))
                .andExpect(jsonPath("$.durationDays").value(3));

        assertThat(jdbc.queryForObject("SELECT name FROM trips WHERE id = ?", String.class, tripId))
                .isEqualTo("Nome novo");
    }

    @Test
    void patchTrip_setsAndClearsOrigin() throws Exception {
        UUID tripId = createTrip("2026-11-10", "2026-11-12");

        patchTrip(tripId, "{\"origin\":\"Recife\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origin").value("Recife"));
        patchTrip(tripId, "{\"name\":\"Outro nome\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origin").value("Recife"));
        patchTrip(tripId, "{\"origin\":\"\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origin").isEmpty());
    }

    @Test
    void patchTrip_updatesDatesAndRecalculatesDuration() throws Exception {
        UUID tripId = createTrip("2026-11-10", "2026-11-12");

        patchTrip(tripId, """
                {"startDate":"2026-11-09","endDate":"2026-11-14"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startDate").value("2026-11-09"))
                .andExpect(jsonPath("$.endDate").value("2026-11-14"))
                .andExpect(jsonPath("$.durationDays").value(6));
    }

    @Test
    void patchTrip_onlyEndDate_keepsStartDate() throws Exception {
        UUID tripId = createTrip("2026-11-10", "2026-11-12");

        patchTrip(tripId, "{\"endDate\":\"2026-11-11\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startDate").value("2026-11-10"))
                .andExpect(jsonPath("$.endDate").value("2026-11-11"))
                .andExpect(jsonPath("$.durationDays").value(2));
    }

    @Test
    void patchTrip_invalidPeriod_returns400() throws Exception {
        UUID tripId = createTrip("2026-11-10", "2026-11-12");

        patchTrip(tripId, "{\"endDate\":\"2026-11-09\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("End date cannot be before start date"));

        assertThat(jdbc.queryForObject("SELECT end_date FROM trips WHERE id = ?", LocalDate.class, tripId))
                .isEqualTo(LocalDate.of(2026, 11, 12));
    }

    @Test
    void patchTrip_shrinkingWithItinerariesOutside_returns409WithConflictsAndKeepsTrip() throws Exception {
        UUID tripId = createTrip("2026-11-10", "2026-11-15");
        insertItinerary(tripId, "Lisboa", "2026-11-10", "2026-11-12");
        UUID porto = insertItinerary(tripId, "Porto", "2026-11-12", "2026-11-15");

        patchTrip(tripId, "{\"endDate\":\"2026-11-13\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message")
                        .value("Cannot change trip period: itineraries fall outside the new period"))
                .andExpect(jsonPath("$.conflicts.length()").value(1))
                .andExpect(jsonPath("$.conflicts[0].id").value(porto.toString()))
                .andExpect(jsonPath("$.conflicts[0].name").value("Porto"))
                .andExpect(jsonPath("$.conflicts[0].startDate").value("2026-11-12"))
                .andExpect(jsonPath("$.conflicts[0].endDate").value("2026-11-15"));

        assertThat(jdbc.queryForObject("SELECT end_date FROM trips WHERE id = ?", LocalDate.class, tripId))
                .isEqualTo(LocalDate.of(2026, 11, 15));
    }

    @Test
    void patchTrip_changingPeriodAroundItineraries_returns200() throws Exception {
        UUID tripId = createTrip("2026-11-08", "2026-11-20");
        insertItinerary(tripId, "Lisboa", "2026-11-10", "2026-11-12");

        patchTrip(tripId, """
                {"startDate":"2026-11-10","endDate":"2026-11-12"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.durationDays").value(3));
    }

    @Test
    void patchTrip_nonExistentTrip_returns404() throws Exception {
        patchTrip(UUID.randomUUID(), "{\"name\":\"Viagem Fantasma\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Trip not found"));
    }

    @Test
    void patchTrip_forbiddenWhenNotOwner_returns403() throws Exception {
        UUID tripId = createTrip("2026-11-10", "2026-11-12");

        when(tokenService.validate("other-token"))
                .thenReturn(new AuthenticatedUser("other-user-uid", "other@example.invalid"));
        mvc.perform(post("/auth/register")
                        .header("Authorization", "Bearer other-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uuid":"other-user-uid","username":"otherguy","name":"Other Guy",
                                 "termsOfUseVersion":"1.0","privacyPolicyVersion":"1.0"}
                                """))
                .andExpect(status().isCreated());

        mvc.perform(patch("/trips/" + tripId)
                        .header("Authorization", "Bearer other-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Tentando roubar viagem\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You do not own this trip"));
    }

    @Test
    void patchTrip_blankName_returns400() throws Exception {
        UUID tripId = createTrip("2026-11-10", "2026-11-12");

        patchTrip(tripId, "{\"name\":\"   \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request body"));
    }

    @Test
    void patchTrip_withoutToken_returns401() throws Exception {
        mvc.perform(patch("/trips/" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sem token\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Firebase Bearer token is required"));
    }
}

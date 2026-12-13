package ufcg.software.engineering.trip.share.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.FirebaseTokenService;

/** Integration tests for RF-09 (unallocated cart management) and RF-10 (time constraints) against PostgreSQL. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TripCartPostgresIT {
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer("postgres:16-alpine");
    private static final UUID TRIP = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID BEACH = UUID.fromString("30000000-0000-0000-0000-000000000004");
    private static final String CART_PATH = "/trips/" + TRIP + "/cart-items";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        DATABASE.start();
        properties.add("spring.datasource.url", DATABASE::getJdbcUrl);
        properties.add("spring.datasource.username", DATABASE::getUsername);
        properties.add("spring.datasource.password", DATABASE::getPassword);
        properties.add("spring.flyway.enabled", () -> true);
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @AfterAll
    static void stop() {
        DATABASE.stop();
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
    @MockitoBean FirebaseTokenService tokens;
    @Autowired tools.jackson.databind.json.JsonMapper json;

    @BeforeEach
    void seed() {
        jdbc.execute("TRUNCATE users, auth, places, destinations CASCADE");
        new ResourceDatabasePopulator(new FileSystemResource("scripts/seeds/demo.sql")).execute(dataSource);
        when(tokens.validate("owner")).thenReturn(new AuthenticatedUser("demo-only-alex", "alex@example.invalid"));
        when(tokens.validate("other")).thenReturn(new AuthenticatedUser("demo-only-sam", "sam@example.invalid"));
    }

    @Test
    void managesUnallocatedItemsAndTimeConstraintsEndToEnd() throws Exception {
        String createdTrip = mvc.perform(post("/trips").header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Teste carrinho","startDate":"2031-05-01","endDate":"2031-05-02"}
                                """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String tripId = json.readTree(createdTrip).get("id").asText();
        String cartPath = "/trips/" + tripId + "/cart-items";
        String daysPath = "/trips/" + tripId + "/days";

        String daysBody = mvc.perform(get(daysPath).header("Authorization", "Bearer owner"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String dayOneId = json.readTree(daysBody).get("days").get(0).get("id").asText();

        // Empty cart
        mvc.perform(get(cartPath).header("Authorization", "Bearer owner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unallocatedCount").value(0))
                .andExpect(jsonPath("$.global.length()").value(0))
                .andExpect(jsonPath("$.days.length()").value(0));

        // Add global item
        String added = mvc.perform(post(cartPath).header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeId\":\"" + BEACH + "\",\"durationMinutes\":60}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.unallocatedCount").value(1))
                .andReturn().getResponse().getContentAsString();
        String itemId = json.readTree(added).get("cartItem").get("id").asText();

        // Assign day via PATCH
        mvc.perform(patch(cartPath + "/" + itemId).header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dayId\":\"" + dayOneId + "\",\"durationMinutes\":90}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cartItem.dayId").value(dayOneId))
                .andExpect(jsonPath("$.cartItem.durationMinutes").value(90))
                .andExpect(jsonPath("$.unallocatedCount").value(1));

        // List reflects day assignment and omits empty day 2
        mvc.perform(get(cartPath).header("Authorization", "Bearer owner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unallocatedCount").value(1))
                .andExpect(jsonPath("$.global.length()").value(0))
                .andExpect(jsonPath("$.days.length()").value(1))
                .andExpect(jsonPath("$.days[0].dayId").value(dayOneId))
                .andExpect(jsonPath("$.days[0].date").value("2031-05-01"))
                .andExpect(jsonPath("$.days[0].items[0].id").value(itemId));

        // 2031-05-01 is Thursday (weekday 4). Register opening hours 09:00-17:00 for BEACH.
        jdbc.update("DELETE FROM place_opening_hours WHERE place_id = ?", BEACH);
        jdbc.update("INSERT INTO place_opening_hours (place_id, weekday, opens_at, closes_at) VALUES (?, 4, '09:00', '17:00')",
                BEACH);

        // Set WINDOW outside opening hours -> saves and warns
        mvc.perform(put(cartPath + "/" + itemId + "/time-constraint").header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"WINDOW\",\"start\":\"18:00\",\"end\":\"20:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cartItem.timeConstraint").value("WINDOW"))
                .andExpect(jsonPath("$.cartItem.constraintStart").value("18:00:00"))
                .andExpect(jsonPath("$.cartItem.constraintEnd").value("20:00:00"))
                .andExpect(jsonPath("$.warnings[0]").value("OUTSIDE_OPENING_HOURS"));

        // Rejects duration larger than existing 120-minute window
        mvc.perform(patch(cartPath + "/" + itemId).header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"durationMinutes\":121}"))
                .andExpect(status().isBadRequest());

        // Set WINDOW inside opening hours -> no warning
        mvc.perform(put(cartPath + "/" + itemId + "/time-constraint").header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"WINDOW\",\"start\":\"10:00\",\"end\":\"13:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.warnings.length()").value(0));

        // Schedule the constrained cart item and verify activity preserves its constraint
        mvc.perform(put(daysPath).header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "revision": 0,
                                  "days": [{
                                    "dayId": "%s",
                                    "departureTime": "08:00",
                                    "returnTime": "20:00",
                                    "activities": [
                                      {"cartItemId": "%s", "name": "Praia", "startsAt": "10:30", "durationMinutes": 90, "position": 0},
                                      {"name": "Atividade manual", "startsAt": "14:00", "durationMinutes": 60, "position": 1}
                                    ]
                                  }]
                                }
                                """.formatted(dayOneId, itemId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[0].activities[0].timeConstraint").value("WINDOW"))
                .andExpect(jsonPath("$.days[0].activities[0].constraintStart").value("10:00:00"))
                .andExpect(jsonPath("$.days[0].activities[0].constraintEnd").value("13:00:00"));

        // Return the manual activity (placeId == null) to unallocated cart and verify listing handles null placeId
        String dayDetail = mvc.perform(get(daysPath + "/" + dayOneId).header("Authorization", "Bearer owner"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String scheduledBeachId = json.readTree(dayDetail).get("day").get("activities").get(0).get("id").asText();
        String manualActivityId = json.readTree(dayDetail).get("day").get("activities").get(1).get("id").asText();

        mvc.perform(put(daysPath).header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "revision": 1,
                                  "returnToCartActivityIds": ["%s"],
                                  "days": [{
                                    "dayId": "%s",
                                    "departureTime": "08:00",
                                    "returnTime": "20:00",
                                    "activities": [
                                      {"activityId": "%s", "name": "Praia", "startsAt": "10:30", "durationMinutes": 90, "position": 0}
                                    ]
                                  }]
                                }
                                """.formatted(manualActivityId, dayOneId, scheduledBeachId)))
                .andExpect(status().isOk());

        String cartAfterReturn = mvc.perform(get(cartPath).header("Authorization", "Bearer owner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unallocatedCount").value(1))
                .andExpect(jsonPath("$.global[0].name").value("Atividade manual"))
                .andExpect(jsonPath("$.global[0].placeId").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        String returnedItemId = json.readTree(cartAfterReturn).get("global").get(0).get("id").asText();

        // Delete returned item and confirm itinerary is preserved
        mvc.perform(delete(cartPath + "/" + returnedItemId).header("Authorization", "Bearer owner"))
                .andExpect(status().isNoContent());

        mvc.perform(get(cartPath).header("Authorization", "Bearer owner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unallocatedCount").value(0));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM activities WHERE itinerary_day_id = ?",
                Integer.class, UUID.fromString(dayOneId))).isOne();
    }

    @Test
    void forbidsNonOwnerAcrossAllCartEndpoints() throws Exception {
        UUID itemId = UUID.randomUUID();
        mvc.perform(get(CART_PATH).header("Authorization", "Bearer other"))
                .andExpect(status().isForbidden());
        mvc.perform(patch(CART_PATH + "/" + itemId).header("Authorization", "Bearer other")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"durationMinutes\":60}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete(CART_PATH + "/" + itemId).header("Authorization", "Bearer other"))
                .andExpect(status().isForbidden());
        mvc.perform(put(CART_PATH + "/" + itemId + "/time-constraint").header("Authorization", "Bearer other")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"FREE\"}"))
                .andExpect(status().isForbidden());
    }
}

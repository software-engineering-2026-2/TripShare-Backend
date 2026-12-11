package ufcg.software.engineering.trip.share.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.postgresql.PostgreSQLContainer;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.FirebaseTokenService;

/** Runs the trip routes against the real schema and the demo seed (see scripts/seeds/demo.sql). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TripManagementPostgresIT {
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer("postgres:16-alpine");
    private static final UUID TRIP = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID CITY = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID BEACH = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final String PATH = "/trips/" + TRIP;
    private static final String PREVIEW = PATH + "/delete-preview";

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
        jdbc.execute("TRUNCATE users, auth, places CASCADE");
        new ResourceDatabasePopulator(new FileSystemResource("scripts/seeds/demo.sql")).execute(dataSource);
        when(tokens.validate("owner")).thenReturn(new AuthenticatedUser("demo-only-alex", "alex@example.invalid"));
        when(tokens.validate("other")).thenReturn(new AuthenticatedUser("demo-only-sam", "sam@example.invalid"));
    }

    private ResultActions preview(String query) throws Exception {
        return mvc.perform(get(PREVIEW + query).header("Authorization", "Bearer owner"));
    }

    private ResultActions remove(String query) throws Exception {
        return mvc.perform(delete(PATH + query).header("Authorization", "Bearer owner"));
    }

    private ResultActions edit(String body) throws Exception {
        return mvc.perform(patch(PATH).header("Authorization", "Bearer owner")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    @Test
    void createdTripIsPersistedWithTheNewColumns() throws Exception {
        mvc.perform(post("/trips").header("Authorization", "Bearer other")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Nova viagem","origin":"Recife","startDate":"2031-03-01","endDate":"2031-03-03"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.durationDays").value(3));
        assertThat(count("""
                SELECT count(*) FROM trips t JOIN users u ON u.id = t.user_id
                WHERE u.username = 'demo_sam' AND t.name = 'Nova viagem' AND t.origin = 'Recife'
                  AND t.start_date = '2031-03-01' AND t.end_date = '2031-03-03'
                """)).isOne();
    }

    @Test
    void dailyItinerary_lifecyclePreservesPlanningAndRejectsStaleWrites() throws Exception {
        String created = mvc.perform(post("/trips").header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Roteiro diário","startDate":"2031-05-01","endDate":"2031-05-01"}
                                """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String tripPath = "/trips/" + json.readTree(created).get("id").asText();
        String daysPath = tripPath + "/days";
        String listed = mvc.perform(get(daysPath).header("Authorization", "Bearer owner"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(0))
                .andExpect(jsonPath("$.days.length()").value(1))
                .andExpect(jsonPath("$.days[0].date").value("2031-05-01"))
                .andReturn().getResponse().getContentAsString();
        String day = json.readTree(listed).get("days").get(0).get("id").asText();
        String detailPath = daysPath + "/" + day;
        mvc.perform(get(detailPath).header("Authorization", "Bearer other")).andExpect(status().isForbidden());

        String payload = """
                {"revision":0,"days":[{"dayId":"%s","departureTime":"08:00","returnTime":"20:00",
                 "activities":[{"name":"Passeio","startsAt":"23:30","durationMinutes":60,"position":0}]}]}
                """.formatted(day);
        String conflict = mvc.perform(put(daysPath).header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.warnings[0].code").value("OUTSIDE_DAY_WINDOW"))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get(detailPath).header("Authorization", "Bearer owner"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.day.activities.length()").value(0));
        var confirmed = (tools.jackson.databind.node.ObjectNode) json.readTree(payload);
        confirmed.put("confirmation", json.readTree(conflict).get("confirmation").asText());
        mvc.perform(put(daysPath).header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(confirmed)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.days[0].activities[0].endsAt").value("2031-05-02T00:30:00"));
        mvc.perform(patch(tripPath).header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"endDate\":\"2031-05-03\"}"))
                .andExpect(status().isOk());
        mvc.perform(get(daysPath).header("Authorization", "Bearer owner"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.days.length()").value(3)).andExpect(jsonPath("$.days[0].id").value(day));
        mvc.perform(put(daysPath).header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(confirmed)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.revision").value(2));
        mvc.perform(patch(tripPath).header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"startDate\":\"2031-05-02\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.dates[0]").value("2031-05-01"));
        mvc.perform(delete(detailPath + "/activities?confirm=true&revision=2").header("Authorization", "Bearer owner"))
                .andExpect(status().isNoContent());
        mvc.perform(patch(tripPath).header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"2031-05-02\",\"endDate\":\"2031-05-04\"}"))
                .andExpect(status().isOk());
        mvc.perform(get(detailPath).header("Authorization", "Bearer owner")).andExpect(status().isNotFound());
        mvc.perform(get(daysPath).header("Authorization", "Bearer owner"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(4))
                .andExpect(jsonPath("$.days.length()").value(3))
                .andExpect(jsonPath("$.days[0].date").value("2031-05-02"))
                .andExpect(jsonPath("$.days[2].date").value("2031-05-04"));
    }

    @Test
    void dailyItinerary_movesCartItemAtomicallyAndRejectsForeignDays() throws Exception {
        String daysPath = PATH + "/days";
        UUID source = dayId("2030-01-12");
        UUID target = dayId("2030-01-14");
        UUID item = UUID.fromString("80000000-0000-0000-0000-000000000002");
        String schedule = """
                {"revision":0,"days":[{"dayId":"%s","departureTime":"08:00","returnTime":"20:00",
                 "activities":[{"cartItemId":"%s","startsAt":"17:00","position":0}]}]}
                """.formatted(source, item);

        UUID foreign = UUID.randomUUID();
        String foreignDay = schedule.replace(source.toString(), foreign.toString());
        saveDays(daysPath, foreignDay).andExpect(status().isNotFound());
        saveDays(daysPath, schedule.replace("17:00", "16:30")).andExpect(status().isBadRequest());
        assertThat(count("SELECT count(*) FROM cart_items WHERE id=?", item)).isOne();

        String scheduled = saveDays(daysPath, schedule).andExpect(status().isOk())
                .andExpect(jsonPath("$.days[0].activities[0].timeConstraint").value("WINDOW"))
                .andReturn().getResponse().getContentAsString();
        UUID activity = UUID.fromString(json.readTree(scheduled).at("/days/0/activities/0/id").asText());
        assertThat(count("SELECT count(*) FROM cart_items WHERE id=?", item)).isZero();

        String move = """
                {"revision":1,"days":[
                 {"dayId":"%s","departureTime":"08:00","returnTime":"20:00","activities":[]},
                 {"dayId":"%s","departureTime":"08:00","returnTime":"20:00",
                  "activities":[{"activityId":"%s","startsAt":"17:30","position":0}]}]}
                """.formatted(source, target, activity);
        saveDays(daysPath, move).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM activities WHERE id=? AND itinerary_day_id=?", activity, target)).isOne();
        String returnToCart = """
                {"revision":2,"days":[{"dayId":"%s","departureTime":"08:00","returnTime":"20:00","activities":[]}],
                 "returnToCartActivityIds":["%s"]}
                """.formatted(target, activity);

        jdbc.execute("CREATE TABLE activity_deletion_guard (activity_id uuid REFERENCES activities(id) DEFERRABLE INITIALLY DEFERRED)");
        try {
            jdbc.update("INSERT INTO activity_deletion_guard VALUES (?)", activity);
            saveDays(daysPath, returnToCart).andExpect(status().isInternalServerError());
            assertThat(count("SELECT count(*) FROM activities WHERE id=?", activity)).isOne();
            assertThat(count("SELECT count(*) FROM cart_items WHERE name='Sunset viewpoint'")).isZero();
        } finally {
            jdbc.execute("DROP TABLE activity_deletion_guard");
        }
        saveDays(daysPath, returnToCart).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(3));
        assertThat(count("SELECT count(*) FROM activities WHERE id=?", activity)).isZero();
        assertThat(count("""
                SELECT count(*) FROM cart_items WHERE name='Sunset viewpoint' AND itinerary_day_id IS NULL
                AND duration_minutes=60 AND time_constraint='WINDOW' AND constraint_start='17:00'
                AND constraint_end='19:00'
                """)).isOne();
    }

    @Test
    void concurrentShrinkAndSave_sameDate_onlyOneMutationCommits() throws Exception {
        jdbc.update("DELETE FROM itineraries WHERE id=?", BEACH);
        UUID lastDay = dayId("2030-01-14");
        String payload = """
                {"revision":0,"days":[{"dayId":"%s","departureTime":"08:00","returnTime":"20:00",
                 "activities":[{"name":"Novo plano","startsAt":"10:00","durationMinutes":60,"position":0}]}]}
                """.formatted(lastDay);
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        try {
            var shrink = executor.submit(() -> {
                ready.countDown();
                if (!ready.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent save did not start");
                return edit("{\"endDate\":\"2030-01-13\"}").andReturn().getResponse().getStatus();
            });
            var save = executor.submit(() -> {
                ready.countDown();
                if (!ready.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent shrink did not start");
                return saveDays(PATH + "/days", payload).andReturn().getResponse().getStatus();
            });
            int shrinkStatus = shrink.get(15, TimeUnit.SECONDS);
            assertThat(java.util.List.of(shrinkStatus, save.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
            assertThat(count("SELECT count(*) FROM itinerary_days WHERE id=?", lastDay))
                    .isEqualTo(shrinkStatus == 200 ? 0 : 1);
            assertThat(count("SELECT count(*) FROM activities WHERE itinerary_day_id=?", lastDay))
                    .isEqualTo(shrinkStatus == 200 ? 0 : 1);
        } finally {
            executor.shutdownNow();
        }
    }

    private UUID dayId(String date) {
        return jdbc.queryForObject("SELECT id FROM itinerary_days WHERE trip_id=? AND day=CAST(? AS date)",
                UUID.class, TRIP, date);
    }

    private ResultActions saveDays(String path, String payload) throws Exception {
        return mvc.perform(put(path).header("Authorization", "Bearer owner")
                .contentType(MediaType.APPLICATION_JSON).content(payload));
    }

    @Test
    void previewPaginatesItinerariesWithDayAndActivityCounts() throws Exception {
        preview("").andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.last").value(true)).andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(CITY.toString()))
                .andExpect(jsonPath("$.content[0].name").value("Demo City"))
                .andExpect(jsonPath("$.content[0].startDate").value("2030-01-10"))
                .andExpect(jsonPath("$.content[0].endDate").value("2030-01-12"))
                .andExpect(jsonPath("$.content[0].dayCount").value(3))
                .andExpect(jsonPath("$.content[0].activityCount").value(2))
                .andExpect(jsonPath("$.content[1].id").value(BEACH.toString()))
                .andExpect(jsonPath("$.content[1].dayCount").value(3))
                .andExpect(jsonPath("$.content[1].activityCount").value(1))
                .andExpect(jsonPath("$.dayCount").value(5))
                .andExpect(jsonPath("$.activityCount").value(3))
                .andExpect(jsonPath("$.cartItemCount").value(2));
        preview("?page=1&size=1").andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.page").value(1)).andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.last").value(true))
                .andExpect(jsonPath("$.content[0].id").value(BEACH.toString()));
    }

    @Test
    void previewValidatesBoundsAndIncludesTotalsOnEmptyPages() throws Exception {
        for (String query : new String[]{"?page=-1", "?size=0"}) {
            preview(query).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Invalid pagination parameters"));
        }
        preview("?size=101&page=2147483647").andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100)).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(1)).andExpect(jsonPath("$.last").value(true))
                .andExpect(jsonPath("$.content").isEmpty());
        jdbc.update("DELETE FROM itineraries WHERE trip_id=?", TRIP);
        preview("").andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0)).andExpect(jsonPath("$.totalPages").value(0))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void confirmedDeletionCascadesToThePlanningAndPreservesPlaces() throws Exception {
        for (String query : new String[]{"", "?confirm=false", "?confirm=yes", "?confirm=1"}) {
            remove(query).andExpect(status().isBadRequest());
        }
        assertTripIntact();
        remove("?confirm=true").andExpect(status().isNoContent()).andExpect(content().string(""));
        assertThat(count("SELECT count(*) FROM trips WHERE id=?", TRIP)).isZero();
        assertThat(count("SELECT count(*) FROM itineraries")).isZero();
        assertThat(count("SELECT count(*) FROM itinerary_days")).isZero();
        assertThat(count("SELECT count(*) FROM activities")).isZero();
        assertThat(count("SELECT count(*) FROM cart_items")).isZero();
        assertThat(count("SELECT count(*) FROM trip_interests")).isZero();
        assertThat(count("SELECT count(*) FROM places")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM users")).isEqualTo(3);
        preview("").andExpect(status().isNotFound());
        remove("?confirm=true").andExpect(status().isNotFound());
    }

    @Test
    void failedCommitRestoresAllCascadedRows() throws Exception {
        jdbc.execute("CREATE TABLE deletion_guard (trip_id uuid REFERENCES trips(id) DEFERRABLE INITIALLY DEFERRED)");
        try {
            jdbc.update("INSERT INTO deletion_guard VALUES (?)", TRIP);
            remove("?confirm=true").andExpect(status().isInternalServerError());
            assertTripIntact();
        } finally {
            jdbc.execute("DROP TABLE deletion_guard");
        }
    }

    private void assertTripIntact() {
        assertTripIntact(5);
    }

    private void assertTripIntact(int expectedDays) {
        assertThat(count("SELECT count(*) FROM trips WHERE id=?", TRIP)).isOne();
        assertThat(count("SELECT count(*) FROM itineraries WHERE trip_id=?", TRIP)).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM itinerary_days")).isEqualTo(expectedDays);
        assertThat(count("SELECT count(*) FROM activities")).isEqualTo(3);
    }

    @Test
    void routesRequireAnActiveOwner() throws Exception {
        mvc.perform(get(PREVIEW)).andExpect(status().isUnauthorized());
        mvc.perform(delete(PATH + "?confirm=true")).andExpect(status().isUnauthorized());
        mvc.perform(get(PREVIEW).header("Authorization", "Bearer other")).andExpect(status().isForbidden());
        mvc.perform(delete(PATH + "?confirm=true").header("Authorization", "Bearer other")).andExpect(status().isForbidden());
        mvc.perform(get(PATH + "/places").header("Authorization", "Bearer other")).andExpect(status().isForbidden());
        jdbc.update("UPDATE users SET status='SUSPENDED' WHERE username='demo_alex'");
        preview("").andExpect(status().isForbidden());
        remove("?confirm=true").andExpect(status().isForbidden());
    }

    @Test
    void periodChangeThatLeavesItinerariesOutsideReturnsConflict() throws Exception {
        edit("""
                {"endDate":"2030-01-13"}
                """).andExpect(status().isConflict())
                .andExpect(jsonPath("$.conflicts.length()").value(1))
                .andExpect(jsonPath("$.conflicts[0].id").value(BEACH.toString()));
        edit("""
                {"startDate":"2030-01-11"}
                """).andExpect(status().isConflict())
                .andExpect(jsonPath("$.conflicts[0].id").value(CITY.toString()));
        assertThat(count("SELECT count(*) FROM trips WHERE id=? AND start_date='2030-01-10' AND end_date='2030-01-14'", TRIP))
                .isOne();

        edit("""
                {"startDate":"2030-01-09","endDate":"2030-01-20","name":"Extended trip"}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.durationDays").value(12))
                .andExpect(jsonPath("$.name").value("Extended trip"));
        assertTripIntact(12);
    }

    @Test
    void placesListsCatalogEntriesUsedByTheTrip() throws Exception {
        mvc.perform(get(PATH + "/places").header("Authorization", "Bearer owner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].name").value("Demo Beach Town"))
                .andExpect(jsonPath("$.content[1].name").value("Demo City"))
                .andExpect(jsonPath("$.content[2].name").value("Demo Museum"))
                .andExpect(jsonPath("$.content[2].countryCode").value("BR"));
        jdbc.update("DELETE FROM places WHERE external_id = 'demo-museum'");
        mvc.perform(get(PATH + "/places").header("Authorization", "Bearer owner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        assertThat(count("SELECT count(*) FROM activities WHERE place_id IS NULL")).isEqualTo(3);
    }
}

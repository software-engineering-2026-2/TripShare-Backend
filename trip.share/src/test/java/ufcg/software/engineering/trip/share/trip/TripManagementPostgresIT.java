package ufcg.software.engineering.trip.share.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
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
    void dayDetail_returnsTimelineAndMapDataInVisitOrder() throws Exception {
        UUID day = dayId("2030-01-12");
        UUID place = UUID.fromString("30000000-0000-0000-0000-000000000003");
        jdbc.update("UPDATE places SET latitude=-7.25, longitude=-35.75 WHERE id=?", place);
        // The write API rejects duplicate positions, but existing rows may have them.
        jdbc.update("""
                INSERT INTO activities (id, itinerary_day_id, place_id, name, starts_at, duration_minutes,
                                        position, latitude, longitude)
                VALUES ('70000000-0000-0000-0000-000000000007', ?, NULL, 'Passeio noturno', '23:30', 75, 0, NULL, NULL),
                       ('70000000-0000-0000-0000-000000000004', ?, ?, 'Ponto manual', '10:00', 60, 9, -8.25, -36.75),
                       ('70000000-0000-0000-0000-000000000006', ?, NULL, 'Sem localização', '10:00', 30, 2, NULL, NULL),
                       ('70000000-0000-0000-0000-000000000005', ?, ?, 'Ponto do catálogo', '10:00', 45, 2, NULL, NULL)
                """, day, day, place, day, day, place);

        String detailPath = PATH + "/days/" + day;
        mvc.perform(get(detailPath).header("Authorization", "Bearer other"))
                .andExpect(status().isForbidden());
        mvc.perform(get(detailPath).header("Authorization", "Bearer owner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.day.activities[*].id").value(contains(
                        "70000000-0000-0000-0000-000000000005", "70000000-0000-0000-0000-000000000006",
                        "70000000-0000-0000-0000-000000000004", "70000000-0000-0000-0000-000000000007")))
                .andExpect(jsonPath("$.day.activities[*].position").value(contains(2, 2, 9, 0)))
                .andExpect(jsonPath("$.day.activities[0].startsAt").value("10:00:00"))
                .andExpect(jsonPath("$.day.activities[0].durationMinutes").value(45))
                .andExpect(jsonPath("$.day.activities[0].endsAt").value("2030-01-12T10:45:00"))
                .andExpect(jsonPath("$.day.activities[0].latitude").value(-7.25))
                .andExpect(jsonPath("$.day.activities[0].longitude").value(-35.75))
                .andExpect(jsonPath("$.day.activities[0].locationPending").value(false))
                .andExpect(jsonPath("$.day.activities[1].latitude").value(nullValue()))
                .andExpect(jsonPath("$.day.activities[1].longitude").value(nullValue()))
                .andExpect(jsonPath("$.day.activities[1].locationPending").value(true))
                .andExpect(jsonPath("$.day.activities[2].latitude").value(-8.25))
                .andExpect(jsonPath("$.day.activities[2].longitude").value(-36.75))
                .andExpect(jsonPath("$.day.activities[2].locationPending").value(false))
                .andExpect(jsonPath("$.day.activities[3].startsAt").value("23:30:00"))
                .andExpect(jsonPath("$.day.activities[3].durationMinutes").value(75))
                .andExpect(jsonPath("$.day.activities[3].endsAt").value("2030-01-13T00:45:00"));

        mvc.perform(get(PATH + "/days/" + dayId("2030-01-14")).header("Authorization", "Bearer owner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.day.activities.length()").value(0));
    }

    @Test
    void smartGeneration_confirmsReplacementAndPreservesUnscheduledItems() throws Exception {
        UUID day = dayId("2030-01-12");
        String generate = PATH + "/days/" + day + "/generate";
        jdbc.update("DELETE FROM cart_items WHERE trip_id = ?", TRIP);
        jdbc.update("DELETE FROM activities WHERE itinerary_day_id = ?", day);
        jdbc.update("""
                INSERT INTO activities(itinerary_day_id, name, starts_at, duration_minutes, position,
                                       time_constraint, constraint_start, latitude, longitude)
                VALUES (?, 'Existente', '23:00', 60, 0, 'FIXED_START', '23:00', -7.25, -35.75)
                """, day);
        jdbc.update("""
                INSERT INTO cart_items(trip_id, itinerary_day_id, name, duration_minutes, time_constraint,
                                       constraint_start)
                VALUES (?, ?, 'Sem espaço', 60, 'FIXED_START', '23:30')
                """, TRIP, day);

        generate(generate, "other", """
                {"revision":0}
                """).andExpect(status().isForbidden());
        generate(generate, "owner", """
                {"revision":0,"departureTime":"23:00","returnTime":"20:00"}
                """).andExpect(status().isBadRequest());
        generate(generate, "owner", """
                {"revision":0}
                """).andExpect(status().isConflict())
                .andExpect(jsonPath("$.dates[0]").value("2030-01-12"));
        generate(generate, "owner", """
                {"revision":999,"confirmReplacement":true}
                """).andExpect(status().isConflict())
                .andExpect(jsonPath("$.revision").value(0));

        generate(generate, "owner", """
                {"revision":0,"confirmReplacement":true}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.days[0].activities.length()").value(1))
                .andExpect(jsonPath("$.totals[0].visitMinutes").value(60))
                .andExpect(jsonPath("$.alerts[*].code").value(contains("OUTSIDE_DAY_WINDOW", "NOT_SCHEDULED")));
        assertThat(count("SELECT count(*) FROM cart_items WHERE trip_id=? AND itinerary_day_id=?", TRIP, day)).isOne();
    }

    @Test
    void smartGeneration_savesConflictingFixedStartsAndAllowsManualConfirmation() throws Exception {
        UUID day = dayId("2030-01-12");
        jdbc.update("DELETE FROM cart_items WHERE trip_id = ?", TRIP);
        jdbc.update("DELETE FROM activities WHERE itinerary_day_id = ?", day);
        jdbc.update("""
                INSERT INTO cart_items(trip_id, itinerary_day_id, name, duration_minutes, time_constraint,
                                       constraint_start)
                VALUES (?, ?, 'Primeira', 60, 'FIXED_START', '09:00'),
                       (?, ?, 'Segunda', 60, 'FIXED_START', '09:00')
                """, TRIP, day, TRIP, day);

        String generated = generate(PATH + "/days/" + day + "/generate", "owner", """
                {"revision":0}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.days[0].activities[1].startsAt").value("10:00:00"))
                .andExpect(jsonPath("$.days[0].activities[1].estimatePending").value(true))
                .andExpect(jsonPath("$.days[0].warnings[0].code").value("CONSTRAINT_VIOLATED"))
                .andReturn().getResponse().getContentAsString();
        assertThat(count("SELECT count(*) FROM cart_items WHERE trip_id=?", TRIP)).isZero();
        var visits = json.readTree(generated).at("/days/0/activities");
        String body = """
                {"revision":1,"days":[{"dayId":"%s","departureTime":"08:00","returnTime":"20:00",
                 "activities":[{"activityId":"%s","startsAt":"09:00","position":0},
                               {"activityId":"%s","startsAt":"10:00","durationMinutes":60,"position":1}]}]}
                """.formatted(day, visits.get(0).get("id").asText(), visits.get(1).get("id").asText());
        String conflict = saveDays(PATH + "/days", body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.warnings[0].code").value("CONSTRAINT_VIOLATED"))
                .andReturn().getResponse().getContentAsString();
        var confirmed = (tools.jackson.databind.node.ObjectNode) json.readTree(body);
        confirmed.put("confirmation", json.readTree(conflict).get("confirmation").asText());
        saveDays(PATH + "/days", confirmed.toString()).andExpect(status().isOk())
                .andExpect(jsonPath("$.days[0].activities[1].estimatePending").value(true));
        jdbc.update("UPDATE activities SET travel_minutes = 5, estimate_pending = false WHERE id = ?",
                UUID.fromString(visits.get(1).get("id").asText()));
        confirmed.put("revision", 2);
        confirmed.remove("confirmation");
        var activities = (tools.jackson.databind.node.ArrayNode) confirmed.at("/days/0/activities");
        var first = (tools.jackson.databind.node.ObjectNode) activities.get(0);
        first.put("latitude", -7.25);
        first.put("longitude", -35.75);
        String editedConflict = saveDays(PATH + "/days", confirmed.toString()).andExpect(status().isConflict())
                .andReturn().getResponse().getContentAsString();
        confirmed.put("confirmation", json.readTree(editedConflict).get("confirmation").asText());
        saveDays(PATH + "/days", confirmed.toString()).andExpect(status().isOk())
                .andExpect(jsonPath("$.days[0].activities[1].estimatePending").value(true))
                .andExpect(jsonPath("$.days[0].activities[1].travelMinutes").value(nullValue()));
    }

    @Test
    void smartGeneration_distributesGlobalsAndRollsBackAllDaysOnWriteFailure() throws Exception {
        String created = mvc.perform(post("/trips").header("Authorization", "Bearer owner")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Distribuição","startDate":"2031-05-01","endDate":"2031-05-02"}
                                """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID trip = UUID.fromString(json.readTree(created).get("id").asText());
        List<UUID> tripDays = jdbc.queryForList("SELECT id FROM itinerary_days WHERE trip_id=? ORDER BY day",
                UUID.class, trip);
        UUID first = tripDays.get(0);
        UUID second = tripDays.get(1);
        jdbc.update("""
                INSERT INTO cart_items(trip_id, itinerary_day_id, name, duration_minutes)
                VALUES (?, ?, 'Vinculado ao primeiro', 60), (?, ?, 'Vinculado ao segundo', 73),
                       (?, NULL, 'Global', 45)
                """, trip, first, trip, second, trip);

        String generate = "/trips/" + trip + "/generate";
        generate(generate, "owner", """
                {"revision":0,"departureTime":"08:00"}
                """).andExpect(status().isBadRequest());
        jdbc.execute("""
                ALTER TABLE activities ADD CONSTRAINT test_generation_reject_second_day
                CHECK (duration_minutes <> 73)
                """);
        try {
            generate(generate, "owner", """
                    {"revision":0}
                    """).andExpect(status().is5xxServerError());
            assertThat(count("SELECT count(*) FROM activities WHERE itinerary_day_id IN (?, ?)", first, second))
                    .isZero();
            assertThat(count("SELECT count(*) FROM cart_items WHERE trip_id=?", trip)).isEqualTo(3);
            assertThat(count("SELECT count(*) FROM trips WHERE id=? AND itinerary_revision=0", trip)).isOne();
        } finally {
            jdbc.execute("ALTER TABLE activities DROP CONSTRAINT test_generation_reject_second_day");
        }

        generate(generate, "owner", """
                {"revision":0}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.days.length()").value(2))
                .andExpect(jsonPath("$.totals[0].visitMinutes").value(105))
                .andExpect(jsonPath("$.totals[1].visitMinutes").value(73));
        assertThat(count("SELECT count(*) FROM cart_items WHERE trip_id=?", trip)).isZero();
    }

    @Test
    void smartGeneration_concurrentCommandsConsumeCartOnlyOnce() throws Exception {
        UUID day = dayId("2030-01-14");
        jdbc.update("DELETE FROM cart_items WHERE trip_id = ?", TRIP);
        jdbc.update("""
                INSERT INTO cart_items(trip_id, itinerary_day_id, name, duration_minutes)
                VALUES (?, ?, 'Visita concorrente', 60)
                """, TRIP, day);
        String path = PATH + "/days/" + day + "/generate";
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        Callable<Integer> command = () -> {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent generation did not start");
            }
            return generate(path, "owner", "{\"revision\":0}").andReturn().getResponse().getStatus();
        };
        try {
            var first = executor.submit(command);
            var second = executor.submit(command);
            start.countDown();
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
            assertThat(count("SELECT count(*) FROM activities WHERE itinerary_day_id=?", day)).isOne();
            assertThat(count("SELECT count(*) FROM cart_items WHERE trip_id=?", TRIP)).isZero();
        } finally {
            executor.shutdownNow();
        }
    }

    private ResultActions generate(String path, String token, String request) throws Exception {
        return mvc.perform(post(path).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(request));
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
        saveDays(daysPath, schedule.replace("17:00", "16:30"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.warnings[0].code").value("CONSTRAINT_VIOLATED"));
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
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].name").value("Demo Beach"))
                .andExpect(jsonPath("$.content[1].name").value("Demo Museum"))
                .andExpect(jsonPath("$.content[1].countryCode").value("BR"));
        jdbc.update("DELETE FROM places WHERE external_id = 'demo-museum'");
        mvc.perform(get(PATH + "/places").header("Authorization", "Bearer owner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        assertThat(count("SELECT count(*) FROM activities WHERE place_id IS NULL")).isEqualTo(2);
    }
}

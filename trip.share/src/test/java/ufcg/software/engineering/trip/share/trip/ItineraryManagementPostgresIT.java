package ufcg.software.engineering.trip.share.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.sql.Connection;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.FileSystemResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.ExternalPlaceClient;
import ufcg.software.engineering.trip.share.service.FirebaseTokenService;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ItineraryManagementPostgresIT {
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer("postgres:16-alpine");
    private static final UUID TRIP = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID CITY = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID BEACH = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final UUID PLACE = UUID.fromString("30000000-0000-0000-0000-000000000003");
    private static final String PATH = "/trips/" + TRIP;
    private static final String COLLECTION = PATH + "/itineraries";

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
    @MockitoBean ExternalPlaceClient externalPlaces;

    @BeforeEach
    void seed() {
        jdbc.execute("TRUNCATE users, auth, places CASCADE");
        new ResourceDatabasePopulator(new FileSystemResource("scripts/seeds/demo.sql")).execute(dataSource);
        when(tokens.validate("owner")).thenReturn(new AuthenticatedUser("demo-only-alex", "alex@example.invalid"));
        when(tokens.validate("other")).thenReturn(new AuthenticatedUser("demo-only-sam", "sam@example.invalid"));
    }

    private ResultActions create(String body) throws Exception {
        return mvc.perform(post(COLLECTION).header("Authorization", "Bearer owner")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions edit(UUID id, String body) throws Exception {
        return mvc.perform(patch(COLLECTION + "/" + id).header("Authorization", "Bearer owner")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    @Test
    void queries_seededPlanning_shouldReturnScopedTripAndItineraryData() throws Exception {
        mvc.perform(get("/trips").header("Authorization", "Bearer owner")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(TRIP.toString()));
        mvc.perform(get("/trips").header("Authorization", "Bearer other")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(PATH).header("Authorization", "Bearer owner")).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Demo coastal trip"))
                .andExpect(jsonPath("$.durationDays").value(5)).andExpect(jsonPath("$.itineraries").doesNotExist());
        mvc.perform(get(COLLECTION).header("Authorization", "Bearer owner")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].id").value(CITY.toString()))
                .andExpect(jsonPath("$.content[1].id").value(BEACH.toString()))
                .andExpect(jsonPath("$.content[0].days").doesNotExist());
    }

    @Test
    void createAndEditItinerary_shouldCommitWithoutChildrenOrExternalRequests() throws Exception {
        create("""
                {"name":" Manual ","description":" Texto ","startDate":"2030-01-10","endDate":"2030-01-14"}
                """).andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Manual"))
                .andExpect(jsonPath("$.placeId").isEmpty());
        UUID id = jdbc.queryForObject("SELECT id FROM itineraries WHERE name='Manual'", UUID.class);
        assertThat(count("SELECT count(*) FROM itinerary_days WHERE itinerary_id=?", id)).isZero();
        assertThat(count("SELECT count(*) FROM itinerary_days")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM activities")).isEqualTo(3);
        edit(id, """
                {"name":" Edited ","description":" ","placeId":"%s","startDate":"2030-01-11","endDate":"2030-01-13"}
                """.formatted(PLACE)).andExpect(status().isOk()).andExpect(jsonPath("$.description").isEmpty());
        mvc.perform(get(COLLECTION + "/" + id).header("Authorization", "Bearer owner")).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Edited")).andExpect(jsonPath("$.tripId").value(TRIP.toString()))
                .andExpect(jsonPath("$.placeId").value(PLACE.toString())).andExpect(jsonPath("$.description").isEmpty())
                .andExpect(jsonPath("$.startDate").value("2030-01-11")).andExpect(jsonPath("$.endDate").value("2030-01-13"));
        assertThat(count("""
                SELECT count(*) FROM itineraries WHERE id=? AND name='Edited' AND description IS NULL
                AND trip_id=? AND place_id=? AND start_date='2030-01-11' AND end_date='2030-01-13'
                """, id, TRIP, PLACE)).isOne();
        verifyNoInteractions(externalPlaces);
    }

    @Test
    void editItinerary_excludingPersistedDays_shouldReturn409AndRollbackAllFields() throws Exception {
        edit(CITY, """
                {"name":"Must roll back","description":"Must roll back","placeId":"%s","startDate":"2030-01-11"}
                """.formatted(PLACE)).andExpect(status().isConflict());
        edit(CITY, "{\"endDate\":\"2030-01-10\"}").andExpect(status().isConflict());
        mvc.perform(get(COLLECTION + "/" + CITY).header("Authorization", "Bearer owner")).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Demo City"))
                .andExpect(jsonPath("$.description").value("Museums and city center."))
                .andExpect(jsonPath("$.placeId").value("30000000-0000-0000-0000-000000000001"))
                .andExpect(jsonPath("$.startDate").value("2030-01-10")).andExpect(jsonPath("$.endDate").value("2030-01-12"));
        assertThat(count("SELECT count(*) FROM itinerary_days WHERE itinerary_id=?", CITY)).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM activities")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM itinerary_days WHERE itinerary_id=? AND day='2030-01-10'", CITY)).isOne();
    }

    @Test
    void deleteItinerary_confirmed_shouldCascadeAndPreserveSiblingTripAndPlaces() throws Exception {
        for (String query : new String[]{"", "?confirm=false", "?confirm=TRUE"}) {
            mvc.perform(delete(COLLECTION + "/" + CITY + query).header("Authorization", "Bearer owner"))
                    .andExpect(status().isBadRequest());
            assertThat(count("SELECT count(*) FROM itineraries")).isEqualTo(2);
            assertThat(count("SELECT count(*) FROM itinerary_days")).isEqualTo(3);
            assertThat(count("SELECT count(*) FROM activities")).isEqualTo(3);
        }
        mvc.perform(delete(COLLECTION + "/" + CITY + "?confirm=true").header("Authorization", "Bearer owner"))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        assertThat(count("SELECT count(*) FROM itineraries WHERE id=?", CITY)).isZero();
        assertThat(count("SELECT count(*) FROM itinerary_days WHERE itinerary_id=?", CITY)).isZero();
        assertThat(count("SELECT count(*) FROM itineraries WHERE id=?", BEACH)).isOne();
        assertThat(count("SELECT count(*) FROM itinerary_days WHERE itinerary_id=?", BEACH)).isOne();
        assertThat(count("SELECT count(*) FROM activities")).isOne();
        assertThat(count("SELECT count(*) FROM activities WHERE name='Beach day'")).isOne();
        assertThat(count("SELECT count(*) FROM trips WHERE id=?", TRIP)).isOne();
        assertThat(count("SELECT count(*) FROM places")).isEqualTo(3);
        mvc.perform(get(COLLECTION + "/" + CITY).header("Authorization", "Bearer owner"))
                .andExpect(status().isNotFound());
        mvc.perform(get(COLLECTION + "/" + BEACH).header("Authorization", "Bearer owner"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Demo Beach Town"));
    }

    @Test
    void deleteItinerary_failureAtCommit_shouldRestoreItineraryAndAllChildren() throws Exception {
        jdbc.execute("CREATE TABLE itinerary_deletion_guard (itinerary_id uuid REFERENCES itineraries(id) DEFERRABLE INITIALLY DEFERRED)");
        try {
            jdbc.update("INSERT INTO itinerary_deletion_guard VALUES (?)", CITY);
            mvc.perform(delete(COLLECTION + "/" + CITY + "?confirm=true").header("Authorization", "Bearer owner"))
                    .andExpect(status().isInternalServerError());
            assertThat(count("SELECT count(*) FROM itineraries WHERE id=?", CITY)).isOne();
            assertThat(count("SELECT count(*) FROM itinerary_days WHERE itinerary_id=?", CITY)).isEqualTo(2);
            assertThat(count("""
                    SELECT count(*) FROM activities a JOIN itinerary_days d ON d.id=a.itinerary_day_id
                    WHERE d.itinerary_id=?
                    """, CITY)).isEqualTo(2);
            assertThat(count("SELECT count(*) FROM itineraries WHERE id=?", BEACH)).isOne();
            assertThat(count("SELECT count(*) FROM activities")).isEqualTo(3);
            assertThat(count("SELECT count(*) FROM places")).isEqualTo(3);
        } finally {
            jdbc.execute("DROP TABLE itinerary_deletion_guard");
        }
    }

    @Test
    void periodTriggers_directWrites_shouldProtectCommittedPlanning() {
        assertThatThrownBy(() -> jdbc.update("UPDATE itineraries SET start_date='2030-01-09' WHERE id=?", CITY))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("Itinerary period must be inside the trip period");
        assertThatThrownBy(() -> jdbc.update("UPDATE itineraries SET start_date='2030-01-11' WHERE id=?", CITY))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("Remove itinerary days outside the new itinerary period first");
        assertThatThrownBy(() -> jdbc.update("UPDATE trips SET end_date='2030-01-13' WHERE id=?", TRIP))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("Adjust itineraries outside the new trip period first");
        assertThat(jdbc.queryForObject("SELECT start_date FROM itineraries WHERE id=?", LocalDate.class, CITY))
                .isEqualTo(LocalDate.of(2030, 1, 10));
        assertThat(jdbc.queryForObject("SELECT end_date FROM trips WHERE id=?", LocalDate.class, TRIP))
                .isEqualTo(LocalDate.of(2030, 1, 14));
        assertThat(count("SELECT count(*) FROM itinerary_days")).isEqualTo(3);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void concurrentItineraryCreationAndTripShrink_shouldReturn409AndKeepCommittedPeriodsConsistent(boolean createFirst)
            throws Exception {
        jdbc.update("DELETE FROM itineraries WHERE trip_id=?", TRIP);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try (Connection first = dataSource.getConnection()) {
            first.setAutoCommit(false);
            try {
                int blocker;
                try (var statement = first.createStatement(); ResultSet result = statement.executeQuery("SELECT pg_backend_pid()")) {
                    result.next();
                    blocker = result.getInt(1);
                }
                try (var statement = first.createStatement()) {
                    if (createFirst) {
                        statement.executeUpdate("""
                                INSERT INTO itineraries (trip_id,name,start_date,end_date)
                                VALUES ('%s','Concurrent stop','2030-01-14','2030-01-14')
                                """.formatted(TRIP));
                    } else {
                        statement.executeUpdate("UPDATE trips SET end_date='2030-01-13' WHERE id='" + TRIP + "'");
                    }
                }
                Future<ResultActions> second = executor.submit(() -> {
                    if (createFirst) {
                        return mvc.perform(patch(PATH).header("Authorization", "Bearer owner")
                                .contentType(MediaType.APPLICATION_JSON).content("{\"endDate\":\"2030-01-13\"}"));
                    }
                    return create("""
                            {"name":"Concurrent stop","startDate":"2030-01-14","endDate":"2030-01-14"}
                            """);
                });

                // Observe an actual PostgreSQL lock wait before allowing the first transaction to commit.
                awaitBlockedRequest(blocker, second);
                first.commit();
                second.get(15, TimeUnit.SECONDS).andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));
            } finally {
                first.rollback();
            }
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }

        // These reads use fresh connections after both transactions have completed.
        assertThat(jdbc.queryForObject("SELECT end_date FROM trips WHERE id=?", LocalDate.class, TRIP))
                .isEqualTo(LocalDate.of(2030, 1, createFirst ? 14 : 13));
        assertThat(count("SELECT count(*) FROM itineraries WHERE trip_id=?", TRIP)).isEqualTo(createFirst ? 1 : 0);
        assertThat(count("""
                SELECT count(*) FROM itineraries i JOIN trips t ON t.id=i.trip_id
                WHERE i.start_date<t.start_date OR i.end_date>t.end_date
                """)).isZero();
        assertThat(count("SELECT count(*) FROM itinerary_days")).isZero();
        assertThat(count("SELECT count(*) FROM activities")).isZero();
    }

    private void awaitBlockedRequest(int blocker, Future<?> request) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (count("SELECT count(*) FROM pg_stat_activity WHERE ? = ANY(pg_blocking_pids(pid))", blocker) > 0) {
                return;
            }
            if (request.isDone()) {
                request.get(1, TimeUnit.SECONDS);
                throw new AssertionError("Concurrent request completed before reaching the database lock");
            }
            Thread.sleep(20);
        }
        throw new AssertionError("Concurrent request did not wait on the held PostgreSQL lock");
    }
}

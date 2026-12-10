package ufcg.software.engineering.trip.share.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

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
    void previewPaginatesItinerariesWithDayAndActivityCounts() throws Exception {
        preview("").andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.last").value(true)).andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(CITY.toString()))
                .andExpect(jsonPath("$.content[0].name").value("Demo City"))
                .andExpect(jsonPath("$.content[0].startDate").value("2030-01-10"))
                .andExpect(jsonPath("$.content[0].endDate").value("2030-01-12"))
                .andExpect(jsonPath("$.content[0].dayCount").value(2))
                .andExpect(jsonPath("$.content[0].activityCount").value(2))
                .andExpect(jsonPath("$.content[1].id").value(BEACH.toString()))
                .andExpect(jsonPath("$.content[1].dayCount").value(1))
                .andExpect(jsonPath("$.content[1].activityCount").value(1));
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
        assertThat(count("SELECT count(*) FROM trips WHERE id=?", TRIP)).isOne();
        assertThat(count("SELECT count(*) FROM itineraries WHERE trip_id=?", TRIP)).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM itinerary_days")).isEqualTo(3);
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
        assertTripIntact();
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

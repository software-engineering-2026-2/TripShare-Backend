package ufcg.software.engineering.trip.share;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.FileSystemResource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.postgresql.PostgreSQLContainer;

class DatabaseMigrationIT {

    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer("postgres:16-alpine");
    private static final int MIGRATIONS = 1;
    private static final String USER = "10000000-0000-0000-0000-000000000001";
    private static final String TRIP = "40000000-0000-0000-0000-000000000001";
    private static final String CITY = "60000000-0000-0000-0000-000000000001";
    private static final String BEACH = "60000000-0000-0000-0000-000000000002";
    private static final String CITY_FIRST_DAY = "50000000-0000-0000-0000-000000000001";
    private static final String MUSEUM_PLACE = "30000000-0000-0000-0000-000000000003";
    private static final String MUSEUM_ACTIVITY = "70000000-0000-0000-0000-000000000001";
    private String schema;

    @BeforeAll
    static void startDatabase() {
        // Deliberately fails when Docker is unavailable; this profile must never silently skip.
        DATABASE.start();
    }

    @AfterAll
    static void stopDatabase() {
        DATABASE.stop();
    }

    @BeforeEach
    void createIsolatedSchema() throws SQLException {
        schema = "test_" + UUID.randomUUID().toString().replace("-", "");
        try (var connection = DriverManager.getConnection(DATABASE.getJdbcUrl(), DATABASE.getUsername(), DATABASE.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
        }
    }

    private Flyway flyway(String... locations) {
        return Flyway.configure().dataSource(DATABASE.getJdbcUrl(), DATABASE.getUsername(), DATABASE.getPassword())
            .defaultSchema(schema).schemas(schema)
            .locations(locations.length == 0 ? new String[]{"classpath:db/migration"} : locations)
            .validateOnMigrate(true).validateMigrationNaming(true).cleanDisabled(true)
            .baselineOnMigrate(false).outOfOrder(false).ignoreMigrationPatterns(new String[0]).load();
    }

    private Connection connection() throws SQLException {
        var connection = DriverManager.getConnection(DATABASE.getJdbcUrl(), DATABASE.getUsername(), DATABASE.getPassword());
        try (var statement = connection.createStatement()) {
            statement.execute("SET search_path TO " + schema);
        }
        return connection;
    }

    private void execute(String sql) throws SQLException {
        try (var connection = connection(); var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private long count(String sql) throws SQLException {
        try (var connection = connection(); var statement = connection.createStatement(); var result = statement.executeQuery(sql)) {
            result.next();
            return result.getLong(1);
        }
    }

    private String value(String sql) throws SQLException {
        try (var connection = connection(); var statement = connection.createStatement(); var result = statement.executeQuery(sql)) {
            result.next();
            return result.getString(1);
        }
    }

    private void seed() throws SQLException {
        flyway().migrate();
        try (var connection = connection()) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource("scripts/seeds/demo.sql"));
        }
    }

    private void rejected(String sql) {
        assertThatThrownBy(() -> execute(sql)).isInstanceOf(SQLException.class);
    }

    /** Integrity triggers report check_violation, like CHECK constraints. */
    private void rejectedByCheck(String sql) {
        assertThatThrownBy(() -> execute(sql)).isInstanceOfSatisfying(SQLException.class,
            exception -> assertThat(exception.getSQLState()).isEqualTo("23514"));
    }

    private Path copyMigrations(Path directory) throws IOException {
        try (var files = Files.list(Path.of("src/main/resources/db/migration"))) {
            for (var file : files.toList()) {
                Files.copy(file, directory.resolve(file.getFileName()));
            }
        }
        return directory;
    }

    /** Applies a version that the application does not ship, as a newer deployment would. */
    private void migrateFutureVersion(Path directory) throws IOException {
        copyMigrations(directory);
        Files.writeString(directory.resolve("V" + (MIGRATIONS + 1) + "__future_change.sql"), "CREATE TABLE future_probe(id integer);");
        flyway("filesystem:" + directory).migrate();
    }

    @Test
    void migrate_emptyDatabase_shouldCreateSchemaWithoutData() throws SQLException {
        assertThat(flyway().migrate().migrationsExecuted).isEqualTo(MIGRATIONS);
        assertThat(count("SELECT count(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_type = 'BASE TABLE'"))
            .isEqualTo(8); // 7 domain tables plus Flyway history.
        for (var table : List.of("auth", "users", "places", "trips", "itineraries", "itinerary_days", "activities")) {
            assertThat(count("SELECT count(*) FROM " + table)).isZero();
        }
        assertThat(flyway().migrate().migrationsExecuted).isZero();
        assertThat(count("SELECT count(*) FROM flyway_schema_history WHERE success")).isEqualTo(MIGRATIONS);
    }

    @Test
    void migrate_concurrentInstances_shouldApplyEachVersionOnce() throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> tasks = List.of(() -> flyway().migrate().migrationsExecuted, () -> flyway().migrate().migrationsExecuted);
            var results = executor.invokeAll(tasks);
            assertThat(results.get(0).get() + results.get(1).get()).isEqualTo(MIGRATIONS);
            assertThat(count("SELECT count(*) FROM flyway_schema_history WHERE success")).isEqualTo(MIGRATIONS);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void validate_modifiedMigration_shouldRejectChecksum(@TempDir Path directory) throws IOException {
        copyMigrations(directory);
        var location = "filesystem:" + directory;
        flyway(location).migrate();
        Files.writeString(directory.resolve("V1__create_schema.sql"), "\nSELECT 1;\n", StandardOpenOption.APPEND);
        assertThatThrownBy(() -> flyway(location).migrate()).isInstanceOf(FlywayException.class).hasMessageContaining("checksum");
    }

    @Test
    void migrate_databaseNewerThanApplication_shouldRejectFutureVersion(@TempDir Path directory) throws IOException {
        migrateFutureVersion(directory);
        assertThatThrownBy(() -> flyway().migrate()).isInstanceOf(FlywayException.class);
    }

    @Test
    void springStartup_futureVersion_shouldRejectBeforeJpa(@TempDir Path directory) throws IOException {
        migrateFutureVersion(directory);
        assertThatThrownBy(() -> {
            try (var context = new SpringApplicationBuilder(Application.class).run(
                    "--spring.main.web-application-type=none", "--spring.docker.compose.enabled=false",
                    "--spring.datasource.url=" + DATABASE.getJdbcUrl(),
                    "--spring.datasource.username=" + DATABASE.getUsername(),
                    "--spring.datasource.password=" + DATABASE.getPassword(),
                    "--spring.flyway.default-schema=" + schema, "--spring.flyway.schemas=" + schema)) {
                assertThat(context.isActive()).isFalse();
            }
        }).hasRootCauseInstanceOf(FlywayException.class);
    }

    @Test
    void migrate_unversionedNonEmptySchema_shouldRefuseBaseline() throws SQLException {
        execute("CREATE TABLE existing_data (id integer PRIMARY KEY)");
        assertThatThrownBy(() -> flyway().migrate()).isInstanceOf(FlywayException.class).hasMessageContaining("non-empty");
        assertThat(count("SELECT count(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'existing_data'"))
            .isEqualTo(1);
    }

    @Test
    void migrate_invalidSql_shouldRollBackVersion(@TempDir Path directory) throws Exception {
        copyMigrations(directory);
        flyway("filesystem:" + directory).migrate();
        Files.writeString(directory.resolve("V" + (MIGRATIONS + 1) + "__broken.sql"),
            "CREATE TABLE rollback_probe(id integer); SELECT nonexistent_column FROM rollback_probe;");
        assertThatThrownBy(() -> flyway("filesystem:" + directory).migrate()).isInstanceOf(FlywayException.class);
        assertThat(count("SELECT count(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'rollback_probe'"))
            .isZero();
    }

    @Test
    void seed_repeatedExecution_shouldNotDuplicateOrOverwriteEdits() throws SQLException {
        seed();
        execute("UPDATE users SET name = 'Edited name' WHERE id = '" + USER + "'");
        seed();
        assertThat(count("SELECT count(*) FROM users")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM places")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM trips")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM itineraries")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM itinerary_days")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM activities")).isEqualTo(3);
        assertThat(value("SELECT name FROM users WHERE id = '" + USER + "'")).isEqualTo("Edited name");
    }

    @Test
    void constraints_invalidIdentity_shouldRejectData() throws SQLException {
        seed();
        execute("INSERT INTO auth(id,uuid) VALUES ('01000000-0000-0000-0000-000000000004','new-firebase-uid')");
        rejected("INSERT INTO users(auth_id,username,name,email) VALUES ('01000000-0000-0000-0000-000000000004','DEMO_ALEX','Duplicate','other@example.invalid')");
        rejected("INSERT INTO users(auth_id,username,name,email) VALUES ('01000000-0000-0000-0000-000000000004','another','Duplicate','ALEX@EXAMPLE.INVALID')");
        rejected("INSERT INTO users(username,name,email) VALUES ('missing','Missing auth','missing@example.invalid')");
        rejected("INSERT INTO users(auth_id,username,name,email) VALUES (gen_random_uuid(),'missing','Missing auth','missing@example.invalid')");
        rejected("INSERT INTO users(auth_id,username,name,email) VALUES ('01000000-0000-0000-0000-000000000001','shared','Shared auth','shared@example.invalid')");
        rejected("INSERT INTO auth(uuid) VALUES ('demo-only-alex')");
        rejected("INSERT INTO auth(uuid) VALUES ('   ')");
        rejected("INSERT INTO auth(uuid) VALUES (NULL)");
        rejected("INSERT INTO auth(uuid) VALUES (repeat('a',129))");
        rejected("DELETE FROM auth WHERE uuid = 'demo-only-alex'");
        assertThat(count("SELECT count(*) FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'auth'")).isEqualTo(2);
    }

    @Test
    void constraints_invalidValues_shouldRejectData() throws SQLException {
        seed();
        rejectedByCheck("UPDATE trips SET end_date = start_date - 1 WHERE id = '" + TRIP + "'");
        rejectedByCheck("UPDATE trips SET name = '  ' WHERE id = '" + TRIP + "'");
        rejected("INSERT INTO trips(user_id,name,start_date) VALUES ('" + USER + "','No end','2030-01-01')");
        rejectedByCheck("UPDATE itineraries SET name = '' WHERE id = '" + CITY + "'");
        rejectedByCheck("UPDATE places SET latitude = 91, longitude = 0 WHERE id = '" + MUSEUM_PLACE + "'");
        rejectedByCheck("UPDATE places SET country_code = 'br' WHERE id = '" + MUSEUM_PLACE + "'");
        rejectedByCheck("UPDATE activities SET ends_at = starts_at WHERE id = '" + MUSEUM_ACTIVITY + "'");
        rejectedByCheck("UPDATE activities SET latitude = 10 WHERE id = '" + MUSEUM_ACTIVITY + "'");
        rejectedByCheck("UPDATE activities SET latitude = 0, longitude = 181 WHERE id = '" + MUSEUM_ACTIVITY + "'");
        execute("UPDATE activities SET latitude = -7.23, longitude = -35.88, ends_at = NULL WHERE id = '" + MUSEUM_ACTIVITY + "'");
    }

    @Test
    void planning_periods_shouldStayInsideTheirParents() throws SQLException {
        seed();
        rejectedByCheck("INSERT INTO itineraries(trip_id,name,start_date,end_date) VALUES ('" + TRIP + "','Before','2030-01-09','2030-01-11')");
        rejectedByCheck("UPDATE itineraries SET end_date = '2030-01-15' WHERE id = '" + BEACH + "'");
        rejectedByCheck("INSERT INTO itinerary_days(itinerary_id,day) VALUES ('" + BEACH + "','2030-01-11')");
        rejectedByCheck("UPDATE itinerary_days SET day = '2030-01-13' WHERE id = '" + CITY_FIRST_DAY + "'");
        rejected("INSERT INTO itinerary_days(itinerary_id,day) VALUES ('" + CITY + "','2030-01-10')");
        // Shrinking a parent may not leave children outside the new period.
        rejectedByCheck("UPDATE trips SET end_date = '2030-01-13' WHERE id = '" + TRIP + "'");
        rejectedByCheck("UPDATE itineraries SET start_date = '2030-01-11' WHERE id = '" + CITY + "'");
        // Overlapping itineraries and activity times are permitted.
        execute("INSERT INTO itineraries(trip_id,name,start_date,end_date) VALUES ('" + TRIP + "','Day trip','2030-01-11','2030-01-11')");
        execute("INSERT INTO activities(itinerary_day_id,name,starts_at,ends_at) VALUES ('" + CITY_FIRST_DAY + "','Overlap','11:00','13:00')");
        execute("UPDATE trips SET start_date = '2030-01-01', end_date = '2030-01-31' WHERE id = '" + TRIP + "'");
        execute("UPDATE itineraries SET end_date = '2030-01-11' WHERE id = '" + CITY + "'");
    }

    @Test
    void deleteTrip_shouldCascadePlanningAndKeepCatalog() throws SQLException {
        seed();
        execute("DELETE FROM trips WHERE id = '" + TRIP + "'");
        for (var table : List.of("itineraries", "itinerary_days", "activities")) {
            assertThat(count("SELECT count(*) FROM " + table)).isZero();
        }
        assertThat(count("SELECT count(*) FROM places")).isEqualTo(3);
        execute("DELETE FROM users WHERE id = '" + USER + "'");
        assertThat(count("SELECT count(*) FROM users")).isEqualTo(2);
    }

    @Test
    void deletePlace_shouldKeepItinerariesAndActivities() throws SQLException {
        seed();
        execute("DELETE FROM places");
        assertThat(count("SELECT count(*) FROM itineraries WHERE place_id IS NULL")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM activities WHERE place_id IS NULL")).isEqualTo(3);
        assertThat(value("SELECT name FROM activities WHERE id = '" + MUSEUM_ACTIVITY + "'")).isEqualTo("Demo Museum");
    }

    @Test
    void updates_shouldTouchUpdatedAt() throws SQLException {
        seed();
        execute("UPDATE trips SET updated_at = '2000-01-01T00:00:00Z' WHERE id = '" + TRIP + "'");
        assertThat(count("SELECT count(*) FROM trips WHERE updated_at > '2020-01-01'")).isOne();
        for (var table : List.of("users", "places", "trips", "itineraries", "itinerary_days", "activities")) {
            assertThat(count("""
                SELECT count(*) FROM pg_trigger t JOIN pg_class c ON c.oid = t.tgrelid
                JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = current_schema() AND c.relname = '%s' AND t.tgname = 'trg_%s_updated_at'
                """.formatted(table, table))).isOne();
        }
    }

    @Test
    void schema_foreignKeys_shouldHaveLeadingIndexes() throws SQLException {
        flyway().migrate();
        assertThat(count("""
            SELECT count(*) FROM pg_constraint c JOIN pg_namespace n ON n.oid = c.connamespace
            WHERE n.nspname = current_schema() AND c.contype = 'f'
            AND NOT EXISTS (SELECT 1 FROM pg_index i WHERE i.indrelid = c.conrelid
                AND i.indisvalid AND i.indpred IS NULL AND i.indkey[0] = c.conkey[1])
            """)).isZero();
    }
}

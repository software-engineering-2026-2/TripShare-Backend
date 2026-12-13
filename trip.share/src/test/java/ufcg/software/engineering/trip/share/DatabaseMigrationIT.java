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
    private static final int MIGRATIONS = 5;
    private static final String USER = "10000000-0000-0000-0000-000000000001";
    private static final String TRIP = "40000000-0000-0000-0000-000000000001";
    private static final String CITY = "60000000-0000-0000-0000-000000000001";
    private static final String BEACH = "60000000-0000-0000-0000-000000000002";
    private static final String CITY_FIRST_DAY = "50000000-0000-0000-0000-000000000001";
    private static final String BEACH_DAY = "50000000-0000-0000-0000-000000000003";
    private static final String DUPLICATE_DAY = "50000000-0000-0000-0000-000000000009";
    private static final String CITY_DESTINATION = "90000000-0000-0000-0000-000000000001";
    private static final String BEACH_DESTINATION = "90000000-0000-0000-0000-000000000002";
    private static final String MUSEUM_PLACE = "30000000-0000-0000-0000-000000000003";
    private static final String MUSEUM_ACTIVITY = "70000000-0000-0000-0000-000000000001";
    private static final String DAY_CART_ITEM = "80000000-0000-0000-0000-000000000001";
    private static final List<String> DOMAIN_TABLES = List.of("auth", "users", "terms_acceptances", "interests",
        "countries", "destinations", "places", "place_opening_hours", "trips", "trip_interests", "itineraries", "itinerary_days", "activities",
        "cart_items");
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
            .isEqualTo(DOMAIN_TABLES.size() + 1); // Domain tables plus Flyway history.
        for (var table : DOMAIN_TABLES) {
            // interests (V2) and countries (V5) are reference data; everything else starts empty.
            assertThat(count("SELECT count(*) FROM " + table)).isEqualTo(switch (table) {
                case "interests" -> 7;
                case "countries" -> 250;
                default -> 0;
            });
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
        assertThat(count("SELECT count(*) FROM destinations")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM places")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM trips")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM itineraries")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM itinerary_days")).isEqualTo(5);
        assertThat(count("SELECT count(*) FROM activities")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM cart_items")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM trip_interests")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM place_opening_hours")).isEqualTo(6);
        assertThat(count("SELECT count(*) FROM terms_acceptances")).isEqualTo(2);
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
        rejectedByCheck("UPDATE activities SET duration_minutes = 0 WHERE id = '" + MUSEUM_ACTIVITY + "'");
        rejectedByCheck("UPDATE activities SET travel_minutes = -1 WHERE id = '" + MUSEUM_ACTIVITY + "'");
        rejectedByCheck("UPDATE activities SET position = -1 WHERE id = '" + MUSEUM_ACTIVITY + "'");
        rejected("UPDATE activities SET starts_at = NULL WHERE id = '" + MUSEUM_ACTIVITY + "'");
        rejectedByCheck("UPDATE activities SET latitude = 10 WHERE id = '" + MUSEUM_ACTIVITY + "'");
        rejectedByCheck("UPDATE activities SET latitude = 0, longitude = 181 WHERE id = '" + MUSEUM_ACTIVITY + "'");
        execute("UPDATE activities SET latitude = -7.23, longitude = -35.88 WHERE id = '" + MUSEUM_ACTIVITY + "'");
    }

    @Test
    void migrateV1_existingActivities_shouldMoveUnscheduledToCartAndDeriveDuration() throws SQLException {
        Flyway.configure().configuration(flyway().getConfiguration()).target("1").load().migrate();
        execute("""
            INSERT INTO auth(id,uuid) VALUES ('01000000-0000-0000-0000-000000000001','v1-uid');
            INSERT INTO users(id,auth_id,username,name,email)
                VALUES ('%1$s','01000000-0000-0000-0000-000000000001','v1','V1 user','v1@example.invalid');
            INSERT INTO trips(id,user_id,name,start_date,end_date) VALUES ('%2$s','%1$s','V1 trip','2030-01-10','2030-01-12');
            INSERT INTO itineraries(id,trip_id,name,start_date,end_date) VALUES ('%3$s','%2$s','City','2030-01-10','2030-01-12');
            INSERT INTO itinerary_days(id,itinerary_id,day) VALUES ('%4$s','%3$s','2030-01-10');
            INSERT INTO activities(itinerary_day_id,name,starts_at,ends_at) VALUES
                ('%4$s','Timed','10:00','11:30'), ('%4$s','Open end','15:00',NULL), ('%4$s','Unscheduled',NULL,NULL);
            """.formatted(USER, TRIP, CITY, CITY_FIRST_DAY));

        assertThat(flyway().migrate().migrationsExecuted).isEqualTo(MIGRATIONS - 1);

        assertThat(count("SELECT count(*) FROM activities")).isEqualTo(2);
        assertThat(value("SELECT duration_minutes || ' ' || estimate_pending FROM activities WHERE name = 'Timed'")).isEqualTo("90 false");
        assertThat(value("SELECT duration_minutes || ' ' || estimate_pending FROM activities WHERE name = 'Open end'")).isEqualTo("60 true");
        assertThat(value("SELECT trip_id || ' ' || itinerary_day_id || ' ' || duration_minutes FROM cart_items WHERE name = 'Unscheduled'"))
            .isEqualTo(TRIP + " " + CITY_FIRST_DAY + " 60");
        assertThat(count("SELECT count(*) FROM itinerary_days WHERE trip_id = '" + TRIP + "'")).isEqualTo(3);
        assertThat(value("SELECT departure_time || '-' || return_time FROM itinerary_days WHERE id = '" + CITY_FIRST_DAY + "'"))
            .isEqualTo("08:00:00-20:00:00");
        assertThat(count("SELECT count(*) FROM information_schema.columns WHERE table_schema = current_schema() "
            + "AND table_name = 'activities' AND column_name = 'ends_at'")).isZero();
    }

    @Test
    void migrateV2_matchingWindows_shouldConsolidateDaysAndKeepReferences() throws SQLException {
        createLegacyOverlappingDays();

        assertThat(flyway().migrate().migrationsExecuted).isEqualTo(MIGRATIONS - 2);

        assertThat(count("SELECT count(*) FROM itinerary_days WHERE trip_id = '" + TRIP + "'")).isEqualTo(5);
        assertThat(count("SELECT count(*) FROM itinerary_days WHERE id = '" + DUPLICATE_DAY + "'")).isZero();
        assertThat(value("SELECT departure_time || '-' || return_time FROM itinerary_days WHERE id = '" + CITY_FIRST_DAY + "'"))
            .isEqualTo("07:00:00-21:00:00");
        assertThat(value("SELECT itinerary_day_id || ' ' || latitude || ' ' || longitude FROM activities WHERE id = '" + MUSEUM_ACTIVITY + "'"))
            .isEqualTo(CITY_FIRST_DAY + " -7.230000 -35.880000");
        assertThat(value("SELECT itinerary_day_id FROM cart_items WHERE id = '" + DAY_CART_ITEM + "'"))
            .isEqualTo(CITY_FIRST_DAY);
        assertThat(value("SELECT departure_time || '-' || return_time FROM itinerary_days WHERE day = '2030-01-14'"))
            .isEqualTo("08:00:00-20:00:00");
    }

    @Test
    void migrateV2_differentWindows_shouldFailWithoutChangingLegacyData() throws SQLException {
        createLegacyOverlappingDays();
        execute("UPDATE itinerary_days SET return_time = '22:00' WHERE id = '" + DUPLICATE_DAY + "'");

        assertThatThrownBy(() -> flyway().migrate())
            .isInstanceOf(FlywayException.class)
            .hasMessageContaining("Conflicting daily windows for trip " + TRIP + " on 2030-01-10");

        assertThat(count("SELECT count(*) FROM flyway_schema_history WHERE success")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM itinerary_days WHERE itinerary_id IN ('" + CITY + "','" + BEACH + "')")).isEqualTo(2);
        assertThat(value("SELECT itinerary_day_id FROM activities WHERE id = '" + MUSEUM_ACTIVITY + "'")).isEqualTo(DUPLICATE_DAY);
        assertThat(value("SELECT itinerary_day_id FROM cart_items WHERE id = '" + DAY_CART_ITEM + "'")).isEqualTo(DUPLICATE_DAY);
        assertThat(count("SELECT count(*) FROM information_schema.columns WHERE table_schema = current_schema() "
            + "AND table_name = 'itinerary_days' AND column_name = 'trip_id'")).isZero();
    }

    private void createLegacyOverlappingDays() throws SQLException {
        Flyway.configure().configuration(flyway().getConfiguration()).target("2").load().migrate();
        execute("""
            INSERT INTO auth(id,uuid) VALUES ('01000000-0000-0000-0000-000000000001','v2-uid');
            INSERT INTO users(id,auth_id,username,name,email)
                VALUES ('%1$s','01000000-0000-0000-0000-000000000001','v2','V2 user','v2@example.invalid');
            INSERT INTO trips(id,user_id,name,start_date,end_date)
                VALUES ('%2$s','%1$s','V2 trip','2030-01-10','2030-01-14');
            INSERT INTO itineraries(id,trip_id,name,start_date,end_date) VALUES
                ('%3$s','%2$s','City','2030-01-10','2030-01-12'),
                ('%4$s','%2$s','Beach','2030-01-10','2030-01-14');
            INSERT INTO itinerary_days(id,itinerary_id,day,departure_time,return_time) VALUES
                ('%5$s','%3$s','2030-01-10','07:00','21:00'),
                ('%6$s','%4$s','2030-01-10','07:00','21:00');
            INSERT INTO activities(id,itinerary_day_id,name,starts_at,duration_minutes,latitude,longitude)
                VALUES ('%7$s','%6$s','Visit','10:00',60,-7.23,-35.88);
            INSERT INTO cart_items(id,trip_id,itinerary_day_id,name,duration_minutes)
                VALUES ('%8$s','%2$s','%6$s','Walk',60);
            """.formatted(USER, TRIP, CITY, BEACH, CITY_FIRST_DAY, DUPLICATE_DAY, MUSEUM_ACTIVITY, DAY_CART_ITEM));
    }

    @Test
    void cartItems_shouldKeepDaysInsideTheTripAndValidateTimeConstraints() throws SQLException {
        seed();
        var insert = "INSERT INTO cart_items(trip_id,itinerary_day_id,name,duration_minutes,time_constraint,constraint_start,constraint_end) "
            + "VALUES ('" + TRIP + "',%s,'%s',%d,'%s',%s,%s)";
        execute(insert.formatted("NULL", "Fixed", 60, "FIXED_START", "'09:00'", "NULL"));
        execute(insert.formatted("'" + CITY_FIRST_DAY + "'", "Window", 60, "WINDOW", "'09:00'", "'10:00'"));
        rejectedByCheck(insert.formatted("NULL", "Short window", 90, "WINDOW", "'09:00'", "'10:00'"));
        rejectedByCheck(insert.formatted("NULL", "Free with time", 60, "FREE", "'09:00'", "NULL"));
        rejectedByCheck(insert.formatted("NULL", "Fixed with end", 60, "FIXED_START", "'09:00'", "'10:00'"));
        rejectedByCheck(insert.formatted("NULL", "Unknown", 60, "ANYTIME", "NULL", "NULL"));
        rejectedByCheck(insert.formatted("NULL", "No duration", 0, "FREE", "NULL", "NULL"));
        rejectedByCheck(insert.formatted("NULL", " ", 60, "FREE", "NULL", "NULL"));
        rejectedByCheck("UPDATE cart_items SET travel_minutes = -1 WHERE id = '" + DAY_CART_ITEM + "'");
        rejectedByCheck("UPDATE cart_items SET latitude = 10 WHERE id = '" + DAY_CART_ITEM + "'");
        rejectedByCheck("UPDATE activities SET time_constraint = 'WINDOW', constraint_start = '10:00', constraint_end = '11:00' "
            + "WHERE id = '" + MUSEUM_ACTIVITY + "'"); // The museum visit lasts 120 minutes.

        execute("""
            INSERT INTO trips(id,user_id,name,start_date,end_date) VALUES ('41000000-0000-0000-0000-000000000001','%1$s','Other','2030-01-10','2030-01-12');
            INSERT INTO itinerary_days(id,trip_id,day)
                VALUES ('51000000-0000-0000-0000-000000000001','41000000-0000-0000-0000-000000000001','2030-01-10');
            """.formatted(USER));
        rejectedByCheck(insert.formatted("'51000000-0000-0000-0000-000000000001'", "Other day", 60, "FREE", "NULL", "NULL"));
        rejectedByCheck("UPDATE cart_items SET trip_id = '41000000-0000-0000-0000-000000000001' WHERE id = '" + DAY_CART_ITEM + "'");

        // Removing a day returns its cart items to the global cart.
        execute("DELETE FROM itinerary_days WHERE id = '" + BEACH_DAY + "'");
        assertThat(value("SELECT itinerary_day_id FROM cart_items WHERE id = '" + DAY_CART_ITEM + "'")).isNull();
    }

    @Test
    void planningDetails_shouldValidateDaysPreferencesAndTerms() throws SQLException {
        seed();
        assertThat(value("SELECT departure_time || '-' || return_time FROM itinerary_days WHERE id = '" + CITY_FIRST_DAY + "'"))
            .isEqualTo("08:00:00-20:00:00");
        rejectedByCheck("UPDATE itinerary_days SET departure_time = '20:00' WHERE id = '" + CITY_FIRST_DAY + "'");
        execute("UPDATE itinerary_days SET departure_time = '06:30', return_time = '23:00' WHERE id = '" + CITY_FIRST_DAY + "'");

        rejected("INSERT INTO trip_interests(trip_id,interest_code) VALUES ('" + TRIP + "','MUSEUMS')");
        rejected("INSERT INTO trip_interests(trip_id,interest_code) VALUES ('" + TRIP + "','SHOPPING')");
        rejected("DELETE FROM interests WHERE code = 'MUSEUMS'");
        rejectedByCheck("INSERT INTO interests(code,label) VALUES ('lower','Invalid')");

        rejected("INSERT INTO terms_acceptances(user_id,document,version) VALUES ('" + USER + "','TERMS_OF_USE','demo-1')");
        rejectedByCheck("INSERT INTO terms_acceptances(user_id,document,version) VALUES ('" + USER + "','COOKIES','demo-2')");
        rejectedByCheck("INSERT INTO terms_acceptances(user_id,document,version) VALUES ('" + USER + "','TERMS_OF_USE','  ')");
        execute("INSERT INTO terms_acceptances(user_id,document,version) VALUES ('" + USER + "','TERMS_OF_USE','demo-2')");
        execute("DELETE FROM users WHERE id = '" + USER + "'");
        assertThat(count("SELECT count(*) FROM terms_acceptances")).isZero();
    }

    @Test
    void placeDetails_shouldValidateValuesAndDeleteOpeningHours() throws SQLException {
        seed();
        rejectedByCheck("UPDATE places SET price_level = 5 WHERE id = '" + MUSEUM_PLACE + "'");
        rejectedByCheck("UPDATE places SET estimated_duration_minutes = 0 WHERE id = '" + MUSEUM_PLACE + "'");
        rejected("UPDATE places SET interest_code = 'SHOPPING' WHERE id = '" + MUSEUM_PLACE + "'");
        var hours = "INSERT INTO place_opening_hours(place_id,weekday,opens_at,closes_at) VALUES ('" + MUSEUM_PLACE + "',%d,'%s','%s')";
        rejectedByCheck(hours.formatted(8, "09:00", "10:00"));
        rejectedByCheck(hours.formatted(1, "09:00", "09:00"));
        rejected(hours.formatted(2, "09:00", "18:00"));
        execute(hours.formatted(1, "22:00", "02:00")); // Closes after midnight.

        execute("DELETE FROM places WHERE id = '" + MUSEUM_PLACE + "'");
        assertThat(count("SELECT count(*) FROM place_opening_hours")).isZero();
    }

    @Test
    void planning_periods_shouldStayInsideTheirParents() throws SQLException {
        seed();
        rejectedByCheck("INSERT INTO itineraries(trip_id,name,start_date,end_date) VALUES ('" + TRIP + "','Before','2030-01-09','2030-01-11')");
        rejectedByCheck("UPDATE itineraries SET end_date = '2030-01-15' WHERE id = '" + BEACH + "'");
        rejectedByCheck("INSERT INTO itinerary_days(trip_id,day) VALUES ('" + TRIP + "','2030-01-09')");
        rejectedByCheck("UPDATE itinerary_days SET day = '2030-01-15' WHERE id = '" + CITY_FIRST_DAY + "'");
        rejected("INSERT INTO itinerary_days(trip_id,day) VALUES ('" + TRIP + "','2030-01-10')");
        // Shrinking a parent may not leave children outside the new period.
        rejectedByCheck("UPDATE trips SET end_date = '2030-01-13' WHERE id = '" + TRIP + "'");
        execute("UPDATE itineraries SET start_date = '2030-01-11' WHERE id = '" + CITY + "'");
        execute("DELETE FROM itineraries WHERE id = '" + BEACH + "'");
        assertThat(count("SELECT count(*) FROM itinerary_days WHERE trip_id = '" + TRIP + "'")).isEqualTo(5);
        assertThat(value("SELECT itinerary_day_id FROM cart_items WHERE id = '" + DAY_CART_ITEM + "'")).isEqualTo(BEACH_DAY);
        rejectedByCheck("UPDATE trips SET end_date = '2030-01-13' WHERE id = '" + TRIP + "'");
        // Overlapping itineraries and activity times are permitted.
        execute("INSERT INTO itineraries(trip_id,name,start_date,end_date) VALUES ('" + TRIP + "','Day trip','2030-01-11','2030-01-11')");
        execute("INSERT INTO activities(itinerary_day_id,name,starts_at,duration_minutes) VALUES ('" + CITY_FIRST_DAY + "','Overlap','11:00',120)");
        execute("UPDATE trips SET start_date = '2030-01-01', end_date = '2030-01-31' WHERE id = '" + TRIP + "'");
        execute("UPDATE itineraries SET end_date = '2030-01-11' WHERE id = '" + CITY + "'");
    }

    @Test
    void deleteTrip_shouldCascadePlanningAndKeepCatalog() throws SQLException {
        seed();
        execute("DELETE FROM trips WHERE id = '" + TRIP + "'");
        for (var table : List.of("itineraries", "itinerary_days", "activities", "cart_items", "trip_interests")) {
            assertThat(count("SELECT count(*) FROM " + table)).isZero();
        }
        assertThat(count("SELECT count(*) FROM destinations")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM places")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM interests")).isEqualTo(7);
        execute("DELETE FROM users WHERE id = '" + USER + "'");
        assertThat(count("SELECT count(*) FROM users")).isEqualTo(2);
    }

    @Test
    void migrateV3_existingCities_shouldDiscardThemAndKeepAttractionsAndPlanning() throws SQLException {
        Flyway.configure().configuration(flyway().getConfiguration()).target("3").load().migrate();
        execute("""
            INSERT INTO auth(id,uuid) VALUES ('01000000-0000-0000-0000-000000000001','v3-uid');
            INSERT INTO users(id,auth_id,username,name,email)
                VALUES ('%1$s','01000000-0000-0000-0000-000000000001','v3','V3 user','v3@example.invalid');
            INSERT INTO places(id,name,source) VALUES
                ('31000000-0000-0000-0000-000000000001','Trip city','test'),
                ('31000000-0000-0000-0000-000000000002','Stop city','test'),
                ('31000000-0000-0000-0000-000000000003','Scheduled stop','test'),
                ('31000000-0000-0000-0000-000000000004','Stop in cart','test'),
                ('31000000-0000-0000-0000-000000000005','Unused attraction','test');
            INSERT INTO trips(id,user_id,name,start_date,end_date,destination_place_id)
                VALUES ('%2$s','%1$s','V3 trip','2030-01-10','2030-01-12','31000000-0000-0000-0000-000000000001');
            INSERT INTO itineraries(trip_id,place_id,name,start_date,end_date) VALUES
                ('%2$s','31000000-0000-0000-0000-000000000002','City','2030-01-10','2030-01-12'),
                ('%2$s','31000000-0000-0000-0000-000000000003','Scheduled','2030-01-10','2030-01-12'),
                ('%2$s','31000000-0000-0000-0000-000000000004','Cart','2030-01-10','2030-01-12');
            INSERT INTO itinerary_days(id,trip_id,day) VALUES ('%3$s','%2$s','2030-01-10');
            INSERT INTO activities(itinerary_day_id,place_id,name,starts_at,duration_minutes)
                VALUES ('%3$s','31000000-0000-0000-0000-000000000003','Visit','10:00',60);
            INSERT INTO cart_items(trip_id,place_id,name,duration_minutes)
                VALUES ('%2$s','31000000-0000-0000-0000-000000000004','Later',60);
            """.formatted(USER, TRIP, CITY_FIRST_DAY));

        assertThat(flyway().migrate().migrationsExecuted).isEqualTo(MIGRATIONS - 3);

        assertThat(value("SELECT string_agg(name, ', ' ORDER BY name) FROM places"))
            .isEqualTo("Scheduled stop, Stop in cart, Unused attraction");
        assertThat(count("SELECT count(*) FROM destinations")).isZero();
        assertThat(count("SELECT count(*) FROM trips WHERE destination_id IS NULL")).isOne();
        assertThat(count("SELECT count(*) FROM itineraries WHERE destination_id IS NULL")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM activities WHERE place_id IS NOT NULL")).isOne();
        assertThat(count("SELECT count(*) FROM cart_items WHERE place_id IS NOT NULL")).isOne();
    }

    @Test
    void destinations_invalidValues_shouldRejectData() throws SQLException {
        seed();
        var insert = "INSERT INTO destinations(source,external_id,name,country_code,latitude,longitude) VALUES (%s,%s,%s,%s,%s,%s)";
        execute(insert.formatted("'test'", "'1'", "'Valid'", "'BR'", "-90", "180"));
        rejected(insert.formatted("'test'", "'1'", "'Duplicate'", "'BR'", "0", "0"));
        execute(insert.formatted("'other'", "'1'", "'Same ID in another source'", "'BR'", "0", "0"));
        rejectedByCheck(insert.formatted("' '", "'2'", "'Name'", "'BR'", "0", "0"));
        rejectedByCheck(insert.formatted("'test'", "' '", "'Name'", "'BR'", "0", "0"));
        rejectedByCheck(insert.formatted("'test'", "'2'", "' '", "'BR'", "0", "0"));
        rejectedByCheck(insert.formatted("'test'", "'2'", "'Name'", "'br'", "0", "0"));
        rejectedByCheck(insert.formatted("'test'", "'2'", "'Name'", "'BR'", "91", "0"));
        rejectedByCheck(insert.formatted("'test'", "'2'", "'Name'", "'BR'", "0", "181"));
        rejected(insert.formatted("'test'", "NULL", "'Name'", "'BR'", "0", "0"));
        rejected(insert.formatted("'test'", "'2'", "'Name'", "NULL", "0", "0"));
        rejected(insert.formatted("'test'", "'2'", "'Name'", "'BR'", "NULL", "NULL"));
    }

    @Test
    void migrateV4_demoDestinations_shouldKeepRecords() throws SQLException {
        Flyway.configure().configuration(flyway().getConfiguration()).target("4").load().migrate();
        try (var connection = connection()) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource("scripts/seeds/demo.sql"));
        }
        var snapshot = "SELECT string_agg(concat_ws('|', id, source, external_id, name, country_code, latitude, longitude), ';' ORDER BY id) FROM destinations";
        var before = value(snapshot);

        assertThat(flyway().migrate().migrationsExecuted).isOne();

        assertThat(value(snapshot)).isEqualTo(before).contains("Demo City", "Demo Beach Town");
        assertThat(count("SELECT count(*) FROM destinations WHERE created_by IS NULL")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM trips")).isOne();
        assertThat(count("SELECT count(*) FROM itineraries WHERE destination_id IS NOT NULL")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM places")).isEqualTo(3);
    }

    @Test
    void countries_shouldBeUniqueReferenceDataUsedByDestinations() throws SQLException {
        seed();
        assertThat(value("SELECT string_agg(concat_ws(' ', code, iso3, name), ', ' ORDER BY code) FROM countries "
            + "WHERE code IN ('BO','BR','US','XK')")).isEqualTo("BO BOL Bolivia, BR BRA Brazil, US USA United States, XK XKX Kosovo");
        rejected("INSERT INTO countries(code,iso3,name) VALUES ('BR','ZZZ','Repeated code')");
        rejected("INSERT INTO countries(code,iso3,name) VALUES ('ZZ','BRA','Repeated ISO code')");
        rejected("INSERT INTO countries(code,iso3,name) VALUES ('ZZ','ZZZ','Brazil')");
        rejectedByCheck("INSERT INTO countries(code,iso3,name) VALUES ('zz','ZZZ','Lowercase')");
        var insert = "INSERT INTO destinations(source,external_id,name,country_code,latitude,longitude) VALUES (%s,%s,'Name','%s',0,0)";
        rejectedByForeignKey(insert.formatted("'test'", "'1'", "ZZ"));
        rejectedByForeignKey("DELETE FROM countries WHERE code = 'BR'");
        rejectedByCheck(insert.formatted("'test'", "NULL", "BR")); // Only manual destinations have no provider ID.
        execute(insert.formatted("'MANUAL'", "NULL", "BR"));
        execute(insert.formatted("'MANUAL'", "NULL", "BR"));
    }

    @Test
    void destinationsAndPlaces_shouldNotReplaceEachOther() throws SQLException {
        seed();
        rejectedByForeignKey("UPDATE cart_items SET place_id = '" + CITY_DESTINATION + "'");
        rejectedByForeignKey("UPDATE activities SET place_id = '" + CITY_DESTINATION + "'");
        rejectedByForeignKey("UPDATE trips SET destination_id = '" + MUSEUM_PLACE + "'");
        rejectedByForeignKey("UPDATE itineraries SET destination_id = '" + MUSEUM_PLACE + "'");
        rejectedByForeignKey("UPDATE places SET destination_id = '" + MUSEUM_PLACE + "'");
    }

    private void rejectedByForeignKey(String sql) {
        assertThatThrownBy(() -> execute(sql)).isInstanceOfSatisfying(SQLException.class,
            exception -> assertThat(exception.getSQLState()).isEqualTo("23503"));
    }

    @Test
    void deleteDestination_shouldProtectTripsAndUnlinkStopsAndPlaces() throws SQLException {
        seed();
        rejectedByForeignKey("DELETE FROM destinations WHERE id = '" + CITY_DESTINATION + "'");

        execute("DELETE FROM destinations WHERE id = '" + BEACH_DESTINATION + "'");
        assertThat(count("SELECT count(*) FROM itineraries WHERE id = '" + BEACH + "' AND destination_id IS NULL")).isOne();
        assertThat(count("SELECT count(*) FROM places WHERE name = 'Demo Beach' AND destination_id IS NULL")).isOne();

        execute("UPDATE trips SET destination_id = NULL WHERE id = '" + TRIP + "'");
        execute("DELETE FROM destinations WHERE id = '" + CITY_DESTINATION + "'");
        assertThat(count("SELECT count(*) FROM places")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM itineraries")).isEqualTo(2);
    }

    @Test
    void deletePlace_shouldKeepCartAndActivities() throws SQLException {
        seed();
        execute("DELETE FROM places");
        assertThat(count("SELECT count(*) FROM cart_items WHERE place_id IS NULL")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM activities WHERE place_id IS NULL")).isEqualTo(3);
        assertThat(value("SELECT name FROM activities WHERE id = '" + MUSEUM_ACTIVITY + "'")).isEqualTo("Demo Museum");
    }

    @Test
    void updates_shouldTouchUpdatedAt() throws SQLException {
        seed();
        execute("UPDATE trips SET updated_at = '2000-01-01T00:00:00Z' WHERE id = '" + TRIP + "'");
        assertThat(count("SELECT count(*) FROM trips WHERE updated_at > '2020-01-01'")).isOne();
        for (var table : List.of("users", "destinations", "places", "trips", "itineraries", "itinerary_days", "activities", "cart_items")) {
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

package ufcg.software.engineering.trip.share.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import ufcg.software.engineering.trip.share.models.Destination;
import ufcg.software.engineering.trip.share.models.Place;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PlaceRepositoryPostgresIT {
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer("postgres:16-alpine");
    private static final UUID TRIP = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID OTHER_TRIP = UUID.fromString("40000000-0000-0000-0000-000000000002");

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

    @Autowired private PlaceRepository places;
    @Autowired private DestinationRepository destinations;
    @Autowired private EntityManager entityManager;

    private void sql(String statement, Object... parameters) {
        var query = entityManager.createNativeQuery(statement);
        for (int i = 0; i < parameters.length; i++) {
            query.setParameter(i + 1, parameters[i]);
        }
        query.executeUpdate();
    }

    @BeforeEach
    void createTrips() {
        sql("INSERT INTO auth(id, uuid) VALUES ('01000000-0000-0000-0000-000000000001', 'test-uid')");
        sql("""
                INSERT INTO users(id, auth_id, username, name, email) VALUES
                ('10000000-0000-0000-0000-000000000001', '01000000-0000-0000-0000-000000000001',
                 'tester', 'Tester', 'tester@example.invalid')
                """);
        for (UUID trip : new UUID[]{TRIP, OTHER_TRIP}) {
            sql("""
                    INSERT INTO trips(id, user_id, name, start_date, end_date)
                    VALUES (?1, '10000000-0000-0000-0000-000000000001', 'Trip', '2030-01-10', '2030-01-12')
                    """, trip);
        }
    }

    private UUID itinerary(UUID trip) {
        UUID id = UUID.randomUUID();
        sql("""
                INSERT INTO itineraries(id, trip_id, name, start_date, end_date)
                VALUES (?1, ?2, 'Stop', '2030-01-10', '2030-01-12')
                """, id, trip);
        return id;
    }

    private void activity(UUID itinerary, Place place) {
        sql("""
                INSERT INTO itinerary_days(trip_id, day)
                SELECT trip_id, '2030-01-10'::date FROM itineraries WHERE id = ?1
                ON CONFLICT (trip_id, day) DO NOTHING
                """, itinerary);
        sql("""
                INSERT INTO activities(itinerary_day_id, place_id, name, starts_at, duration_minutes)
                SELECT d.id, ?2, 'Visit', '10:00', 60 FROM itinerary_days d JOIN itineraries i ON i.trip_id = d.trip_id
                WHERE i.id = ?1 AND d.day = '2030-01-10'
                """, itinerary, place.getId());
    }

    @Test
    void findUsedByTrip_shouldReturnDistinctPlacesOfTheTripOrderedStably() {
        Place beta = places.save(Place.create("Beta", "test"));
        Place alpha1 = places.save(Place.create("Alpha", "test"));
        Place alpha2 = places.save(Place.create("Alpha", "test"));
        Place other = places.save(Place.create("Aardvark", "test"));
        places.save(Place.create("Unused", "test"));
        places.flush();
        UUID stop = itinerary(TRIP);
        activity(stop, alpha1);
        activity(itinerary(TRIP), alpha2);
        activity(stop, beta);
        activity(itinerary(OTHER_TRIP), other);
        entityManager.clear();

        var firstPage = places.findUsedByTrip(TRIP, PageRequest.of(0, 2));
        var secondPage = places.findUsedByTrip(TRIP, PageRequest.of(1, 2));

        assertThat(firstPage.getContent()).extracting(Place::getName).containsExactly("Alpha", "Alpha");
        // Postgres orders uuid lexicographically by bytes; compare the hex string instead of UUID.compareTo
        assertThat(firstPage.getContent()).extracting(place -> place.getId().toString()).isSorted();
        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(secondPage.getContent()).extracting(Place::getName).containsExactly("Beta");
    }

    @Test
    void findUsedByTrip_shouldPreserveUnknownValues() {
        Place rich = places.save(Place.create("Rich", "test"));
        Place sparse = places.save(Place.create("Sparse", "test"));
        places.flush();
        sql("""
                UPDATE places SET description = ?1, address = ?2, region = ?3, country_code = ?4,
                    latitude = ?5, longitude = ?6, external_id = ?7, source_url = ?8, category = 'Museum',
                    neighborhood = 'Centro', photo_url = 'https://example.invalid/museum.jpg',
                    price_level = 4, estimated_duration_minutes = 90
                WHERE id = ?9
                """, "Ponto turístico", "Rua Exemplo, 100", "Rio de Janeiro", "BR",
                new BigDecimal("12.345678"), new BigDecimal("-54.123456"), "rich-1", "https://example.invalid/rich",
                rich.getId());
        UUID stop = itinerary(TRIP);
        activity(stop, rich);
        activity(stop, sparse);
        entityManager.clear();

        var found = places.findUsedByTrip(TRIP, PageRequest.of(0, 20)).getContent();

        Place richPlace = found.get(0);
        assertThat(richPlace.getId()).isEqualTo(rich.getId());
        assertThat(richPlace.getDescription()).isEqualTo("Ponto turístico");
        assertThat(richPlace.getAddress()).isEqualTo("Rua Exemplo, 100");
        assertThat(richPlace.getRegion()).isEqualTo("Rio de Janeiro");
        assertThat(richPlace.getCountryCode()).isEqualTo("BR");
        assertThat(richPlace.getLatitude()).isEqualByComparingTo("12.345678");
        assertThat(richPlace.getLongitude()).isEqualByComparingTo("-54.123456");
        assertThat(richPlace.getExternalId()).isEqualTo("rich-1");
        assertThat(richPlace.getSourceUrl()).isEqualTo("https://example.invalid/rich");
        assertThat(richPlace.getSource()).isEqualTo("test");
        assertThat(richPlace.getCategory()).isEqualTo("Museum");
        assertThat(richPlace.getNeighborhood()).isEqualTo("Centro");
        assertThat(richPlace.getPhotoUrl()).isEqualTo("https://example.invalid/museum.jpg");
        assertThat(richPlace.getPriceLevel()).isEqualTo((short) 4);
        assertThat(richPlace.getEstimatedDurationMinutes()).isEqualTo((short) 90);

        Place sparsePlace = found.get(1);
        assertThat(sparsePlace.getId()).isEqualTo(sparse.getId());
        assertThat(sparsePlace.getDescription()).isNull();
        assertThat(sparsePlace.getAddress()).isNull();
        assertThat(sparsePlace.getRegion()).isNull();
        assertThat(sparsePlace.getCountryCode()).isNull();
        assertThat(sparsePlace.getLatitude()).isNull();
        assertThat(sparsePlace.getLongitude()).isNull();
        assertThat(sparsePlace.getDestination()).isNull();
        assertThat(sparsePlace.getExternalId()).isNull();
        assertThat(sparsePlace.getCategory()).isNull();
        assertThat(sparsePlace.getNeighborhood()).isNull();
        assertThat(sparsePlace.getPhotoUrl()).isNull();
        assertThat(sparsePlace.getPriceLevel()).isNull();
        assertThat(sparsePlace.getEstimatedDurationMinutes()).isNull();
    }

    @Test
    void insertExternalPlace_shouldLinkOptionalDestinationAndKeepTheFirstImport() {
        Destination city = destinations.saveAndFlush(Destination.create("test", "city", "City", null, null, "BR",
                new BigDecimal("-10"), new BigDecimal("-30")));
        Destination other = destinations.saveAndFlush(Destination.create("test", "other", "Other", null, null, "BR",
                new BigDecimal("-11"), new BigDecimal("-31")));

        insertPlace("linked", city.getId());
        insertPlace("linked", other.getId());
        insertPlace("unlinked", null);
        entityManager.clear();

        assertThat(places.findBySourceAndExternalId("test", "linked").orElseThrow().getDestination().getId())
                .isEqualTo(city.getId());
        assertThat(places.findBySourceAndExternalId("test", "unlinked").orElseThrow().getDestination()).isNull();
    }

    private void insertPlace(String externalId, UUID destinationId) {
        places.insertExternalPlace("test", externalId, "Imported", null, null, null, null, null, null, null, null,
                null, null, null, destinationId);
    }
}

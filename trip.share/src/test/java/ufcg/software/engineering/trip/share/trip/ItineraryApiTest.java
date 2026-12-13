package ufcg.software.engineering.trip.share.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.ExternalPlaceClient;
import ufcg.software.engineering.trip.share.service.FirebaseTokenService;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:itinerary-api;DB_CLOSE_DELAY=-1;NON_KEYWORDS=DAY")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ItineraryApiTest {
    private static final String VALID = """
            {"name":"Parada","startDate":"2030-01-10","endDate":"2030-01-12"}
            """;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean FirebaseTokenService tokens;
    @MockitoBean ExternalPlaceClient externalPlaces;
    private UUID trip;
    private String collection;

    @BeforeEach
    void prepare() throws Exception {
        for (String table : new String[]{"activities", "itinerary_days", "itineraries", "places", "trips", "users", "auth"}) {
            jdbc.update("DELETE FROM " + table);
        }
        register("owner");
        register("other");
        when(tokens.validate("missing")).thenReturn(new AuthenticatedUser("missing", "missing@example.invalid"));
        when(tokens.validate("invalid")).thenThrow(new BadCredentialsException("Invalid Firebase token"));
        trip = insertTrip("owner");
        collection = "/trips/" + trip + "/itineraries";
    }

    private void register(String uid) throws Exception {
        when(tokens.validate(uid)).thenReturn(new AuthenticatedUser(uid, uid + "@example.invalid"));
        mvc.perform(post("/auth/register").header("Authorization", "Bearer " + uid)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uuid":"%s","username":"%s","name":"Traveler",
                                 "termsOfUseVersion":"1.0","privacyPolicyVersion":"1.0"}
                                """.formatted(uid, uid)))
                .andExpect(status().isCreated());
    }

    private UUID insertTrip(String owner) {
        UUID id = UUID.randomUUID();
        UUID user = jdbc.queryForObject("SELECT id FROM users WHERE username=?", UUID.class, owner);
        jdbc.update("""
                INSERT INTO trips (id,user_id,name,start_date,end_date,created_at,updated_at,version)
                VALUES (?,?,'Viagem','2030-01-10','2030-01-20',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,0)
                """, id, user);
        return id;
    }

    private UUID insertItinerary(UUID parent, String suffix, String name, String date) {
        UUID id = UUID.fromString("60000000-0000-0000-0000-" + suffix);
        jdbc.update("""
                INSERT INTO itineraries (id,trip_id,name,start_date,end_date,created_at,updated_at)
                VALUES (?,?,?,?,?,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
                """, id, parent, name, LocalDate.parse(date), LocalDate.parse(date).plusDays(1));
        return id;
    }

    private UUID destination(String name) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO destinations (id,name,source,external_id,country_code,latitude,longitude,created_at,updated_at)
                VALUES (?,?,'DEMO',?,'BR',-10,-30,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
                """, id, name, id.toString());
        return id;
    }

    private ResultActions call(HttpMethod method, String path, String token, String body) throws Exception {
        var request = request(method, path).contentType(MediaType.APPLICATION_JSON);
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.content(body);
        return mvc.perform(request);
    }

    private ResultActions create(String body) throws Exception {
        return call(HttpMethod.POST, collection, "owner", body);
    }

    private UUID createdId() {
        return jdbc.queryForObject("SELECT id FROM itineraries", UUID.class);
    }

    private ResultActions edit(UUID id, String body) throws Exception {
        return call(HttpMethod.PATCH, collection + "/" + id, "owner", body);
    }

    private ResultActions list(String query) throws Exception {
        return call(HttpMethod.GET, collection + query, "owner", null);
    }

    @Test
    void createItinerary_manualStop_shouldTrimPersistAndReturnWithoutCreatingChildren() throws Exception {
        create("""
                {"name":"  Centro  ","description":"  Museus  ","startDate":"2030-01-10","endDate":"2030-01-10"}
                """).andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.tripId").value(trip.toString())).andExpect(jsonPath("$.name").value("Centro"))
                .andExpect(jsonPath("$.description").value("Museus")).andExpect(jsonPath("$.destinationId").isEmpty())
                .andExpect(jsonPath("$.startDate").value("2030-01-10")).andExpect(jsonPath("$.endDate").value("2030-01-10"))
                .andExpect(jsonPath("$.days").doesNotExist()).andExpect(jsonPath("$.activities").doesNotExist());
        call(HttpMethod.GET, collection + "/" + createdId(), "owner", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Centro")).andExpect(jsonPath("$.description").value("Museus"));
        assertThat(jdbc.queryForObject("SELECT name FROM itineraries", String.class)).isEqualTo("Centro");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM itinerary_days", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM activities", Integer.class)).isZero();
        verifyNoInteractions(externalPlaces);
    }

    @Test
    void createAndEditItinerary_destination_shouldValidateAndReplaceWithoutNetwork() throws Exception {
        UUID first = destination("Centro");
        UUID second = destination("Praia");
        create("""
                {"name":"Parada","destinationId":"%s","startDate":"2030-01-10","endDate":"2030-01-12"}
                """.formatted(first)).andExpect(status().isCreated()).andExpect(jsonPath("$.destinationId").value(first.toString()));
        UUID id = createdId();
        edit(id, "{\"destinationId\":\"" + second + "\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.destinationId").value(second.toString()));
        edit(id, "{\"destinationId\":null}").andExpect(status().isOk())
                .andExpect(jsonPath("$.destinationId").value(second.toString()));
        edit(id, "{\"name\":\"Do not save\",\"destinationId\":\"" + UUID.randomUUID() + "\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Destination not found"));
        call(HttpMethod.GET, collection + "/" + id, "owner", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Parada")).andExpect(jsonPath("$.destinationId").value(second.toString()));
        create("""
                {"name":"Missing","destinationId":"%s","startDate":"2030-01-10","endDate":"2030-01-12"}
                """.formatted(UUID.randomUUID())).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM itineraries", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT destination_id FROM itineraries WHERE id=?", UUID.class, id)).isEqualTo(second);
        verifyNoInteractions(externalPlaces);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}", "{\"name\":\"\",\"startDate\":\"2030-01-10\",\"endDate\":\"2030-01-12\"}",
            "{\"name\":\"   \",\"startDate\":\"2030-01-10\",\"endDate\":\"2030-01-12\"}",
            "{\"name\":\"Parada\",\"endDate\":\"2030-01-12\"}",
            "{\"name\":\"Parada\",\"startDate\":\"2030-01-10\"}",
            "{\"name\":null,\"startDate\":\"2030-01-10\",\"endDate\":\"2030-01-12\"}",
            "{\"name\":\"Parada\",\"startDate\":null,\"endDate\":\"2030-01-12\"}",
            "{\"name\":\"Parada\",\"startDate\":\"invalid\",\"endDate\":\"2030-01-12\"}",
            "{\"name\":\"Parada\",\"startDate\":\"2030-01-12\",\"endDate\":\"2030-01-10\"}",
            "{\"name\":\"Parada\",\"destinationId\":\"invalid\",\"startDate\":\"2030-01-10\",\"endDate\":\"2030-01-12\"}"
    })
    void createItinerary_invalidBody_shouldReturn400WithoutSaving(String body) throws Exception {
        create(body).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM itineraries", Integer.class)).isZero();
    }

    @Test
    void createAndEditItinerary_nameTooLongBeforeTrim_shouldReturn400() throws Exception {
        create("""
                {"name":"%s","startDate":"2030-01-10","endDate":"2030-01-12"}
                """.formatted("x".repeat(120) + " ")).andExpect(status().isBadRequest());
        create(VALID).andExpect(status().isCreated());
        edit(createdId(), "{\"name\":\"" + "x".repeat(121) + "\"}").andExpect(status().isBadRequest());
        edit(createdId(), "{\"name\":\"   \"}").andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT name FROM itineraries", String.class)).isEqualTo("Parada");
    }

    @Test
    void createAndEditItinerary_periodOutsideTrip_shouldReturn409AndAllowOverlappingStops() throws Exception {
        for (String period : new String[]{
                "\"startDate\":\"2030-01-09\",\"endDate\":\"2030-01-12\"",
                "\"startDate\":\"2030-01-10\",\"endDate\":\"2030-01-21\""}) {
            create("{\"name\":\"Invalid\"," + period + "}").andExpect(status().isConflict());
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM itineraries", Integer.class)).isZero();
        create(VALID).andExpect(status().isCreated());
        UUID id = createdId();
        create(VALID).andExpect(status().isCreated());
        edit(id, "{\"name\":\"Invalid\",\"endDate\":\"2030-01-21\"}").andExpect(status().isConflict());
        edit(id, "{\"endDate\":\"2030-01-09\"}").andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT name FROM itineraries WHERE id=?", String.class, id)).isEqualTo("Parada");
        assertThat(jdbc.queryForObject("SELECT end_date FROM itineraries WHERE id=?", LocalDate.class, id))
                .isEqualTo(LocalDate.of(2030, 1, 12));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM itineraries", Integer.class)).isEqualTo(2);
    }

    @Test
    void editItinerary_nullOmittedAndEmptyFields_shouldPreserveOrClearAsSpecified() throws Exception {
        create("""
                {"name":"Parada","description":"Original","startDate":"2030-01-10","endDate":"2030-01-12"}
                """).andExpect(status().isCreated());
        UUID id = createdId();
        for (String body : new String[]{"{}", "{\"name\":null,\"description\":null,\"startDate\":null,\"endDate\":null,\"destinationId\":null}"}) {
            edit(id, body).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Parada"))
                    .andExpect(jsonPath("$.description").value("Original"))
                    .andExpect(jsonPath("$.startDate").value("2030-01-10")).andExpect(jsonPath("$.endDate").value("2030-01-12"));
        }
        edit(id, "{\"name\":\" Nova parada \"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Nova parada")).andExpect(jsonPath("$.description").value("Original"));
        for (String description : new String[]{"", "   "}) {
            edit(id, "{\"description\":\" Restore \"}").andExpect(status().isOk())
                    .andExpect(jsonPath("$.description").value("Restore"));
            edit(id, "{\"description\":\"" + description + "\"}").andExpect(status().isOk())
                    .andExpect(jsonPath("$.description").isEmpty());
            assertThat(jdbc.queryForObject("SELECT description FROM itineraries WHERE id=?", String.class, id)).isNull();
        }
        edit(id, "{\"startDate\":\"2030-01-11\",\"endDate\":\"2030-01-13\"}").andExpect(status().isOk());
        call(HttpMethod.GET, collection + "/" + id, "owner", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Nova parada")).andExpect(jsonPath("$.tripId").value(trip.toString()))
                .andExpect(jsonPath("$.startDate").value("2030-01-11")).andExpect(jsonPath("$.endDate").value("2030-01-13"));
    }

    @Test
    void editItinerary_anotherTripIdInBody_shouldKeepOriginalTrip() throws Exception {
        create(VALID).andExpect(status().isCreated());
        UUID id = createdId();
        UUID anotherTrip = insertTrip("owner");
        edit(id, "{\"name\":\"Renamed\",\"tripId\":\"" + anotherTrip + "\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed")).andExpect(jsonPath("$.tripId").value(trip.toString()));
        assertThat(jdbc.queryForObject("SELECT trip_id FROM itineraries WHERE id=?", UUID.class, id)).isEqualTo(trip);
        call(HttpMethod.GET, "/trips/" + anotherTrip + "/itineraries/" + id, "owner", null)
                .andExpect(status().isNotFound());
    }

    @Test
    void listItineraries_tiesAndPagination_shouldOrderByDateNameAndIdAndScopeToTrip() throws Exception {
        UUID third = insertItinerary(trip, "000000000003", "Beta", "2030-01-10");
        UUID second = insertItinerary(trip, "000000000002", "Alpha", "2030-01-10");
        UUID first = insertItinerary(trip, "000000000001", "Alpha", "2030-01-10");
        insertItinerary(trip, "000000000004", "Earlier alphabet", "2030-01-11");
        insertItinerary(insertTrip("owner"), "000000000005", "Other trip", "2030-01-10");
        list("").andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(4))
                .andExpect(jsonPath("$.content[0].id").value(first.toString()))
                .andExpect(jsonPath("$.content[1].id").value(second.toString()))
                .andExpect(jsonPath("$.content[2].id").value(third.toString()))
                .andExpect(jsonPath("$.content[0].tripId").value(trip.toString()))
                .andExpect(jsonPath("$.content[0].description").isEmpty()).andExpect(jsonPath("$.content[0].destinationId").isEmpty())
                .andExpect(jsonPath("$.content[0].days").doesNotExist()).andExpect(jsonPath("$.content[0].activities").doesNotExist())
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(4)).andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.last").value(true));
        list("?page=1&size=1").andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(second.toString()))
                .andExpect(jsonPath("$.page").value(1)).andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalPages").value(4)).andExpect(jsonPath("$.last").value(false));
        list("?page=2147483647&size=101").andExpect(status().isOk()).andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.content").isEmpty()).andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(1)).andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void listItineraries_emptyOrInvalidPagination_shouldKeepExistingEnvelope() throws Exception {
        list("").andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0)).andExpect(jsonPath("$.totalPages").value(0))
                .andExpect(jsonPath("$.last").value(true));
        for (String parameter : new String[]{"page=-1", "size=0", "size=-1", "page=invalid"}) {
            list("?" + parameter).andExpect(status().isBadRequest());
        }
    }

    private ResultActions operation(int operation, UUID parent, UUID child, String token) throws Exception {
        String path = "/trips/" + parent + "/itineraries";
        return switch (operation) {
            case 0 -> call(HttpMethod.POST, path, token, VALID);
            case 1 -> call(HttpMethod.GET, path, token, null);
            case 2 -> call(HttpMethod.GET, path + "/" + child, token, null);
            case 3 -> call(HttpMethod.PATCH, path + "/" + child, token, "{\"name\":\"Forbidden\"}");
            default -> call(HttpMethod.DELETE, path + "/" + child + "?confirm=true", token, null);
        };
    }

    @Test
    void allItineraryRoutes_invalidIdentityOrOwnership_shouldRejectIncludingAdmin() throws Exception {
        create(VALID).andExpect(status().isCreated());
        UUID id = createdId();
        for (int operation = 0; operation < 5; operation++) {
            operation(operation, trip, id, null).andExpect(status().isUnauthorized());
            operation(operation, trip, id, "invalid").andExpect(status().isUnauthorized());
            operation(operation, trip, id, "missing").andExpect(status().isNotFound());
            operation(operation, UUID.randomUUID(), id, "owner").andExpect(status().isNotFound());
            operation(operation, trip, id, "other").andExpect(status().isForbidden());
        }
        jdbc.update("UPDATE users SET role='ADMIN' WHERE username='other'");
        for (int operation = 0; operation < 5; operation++) {
            operation(operation, trip, id, "other").andExpect(status().isForbidden());
        }
        jdbc.update("UPDATE users SET status='SUSPENDED' WHERE username='owner'");
        for (int operation = 0; operation < 5; operation++) {
            operation(operation, trip, id, "owner").andExpect(status().isForbidden());
        }
        assertThat(jdbc.queryForObject("SELECT name FROM itineraries WHERE id=?", String.class, id)).isEqualTo("Parada");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM itineraries", Integer.class)).isOne();
    }

    @Test
    void individualRoutes_missingOrMismatchedItinerary_shouldReturn404WithoutMutating() throws Exception {
        UUID other = insertItinerary(insertTrip("owner"), "000000000001", "Other", "2030-01-10");
        UUID foreign = insertItinerary(insertTrip("other"), "000000000002", "Foreign", "2030-01-10");
        for (UUID id : new UUID[]{UUID.randomUUID(), other, foreign}) {
            for (int operation = 2; operation < 5; operation++) {
                operation(operation, trip, id, "owner").andExpect(status().isNotFound());
            }
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM itineraries", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT name FROM itineraries WHERE id=?", String.class, other)).isEqualTo("Other");
        assertThat(jdbc.queryForObject("SELECT name FROM itineraries WHERE id=?", String.class, foreign)).isEqualTo("Foreign");
    }

    @Test
    void deleteItinerary_withoutLiteralConfirmation_shouldPreserveThenDelete() throws Exception {
        create(VALID).andExpect(status().isCreated());
        UUID id = createdId();
        for (String query : new String[]{"", "?confirm=false", "?confirm=yes", "?confirm=1", "?confirm=TRUE"}) {
            call(HttpMethod.DELETE, collection + "/" + id + query, "owner", null).andExpect(status().isBadRequest());
            assertThat(jdbc.queryForObject("SELECT count(*) FROM itineraries WHERE id=?", Integer.class, id)).isOne();
        }
        call(HttpMethod.DELETE, collection + "/" + id + "?confirm=true", "owner", null)
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        call(HttpMethod.GET, collection + "/" + id, "owner", null).andExpect(status().isNotFound());
    }
}

package ufcg.software.engineering.trip.share.destination;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException.Reason.SOURCE_UNAVAILABLE;

import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;
import ufcg.software.engineering.trip.share.dto.ExternalDestinationData;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceData;
import ufcg.software.engineering.trip.share.dto.ExternalPlaceSearchQuery;
import ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.DestinationClient;
import ufcg.software.engineering.trip.share.service.ExternalPlaceClient;
import ufcg.software.engineering.trip.share.service.FirebaseTokenService;

/** Destination routes against the real schema, with simulated providers. The context is renewed to empty the cache. */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class DestinationPostgresIT {
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer("postgres:16-alpine");
    private static final String SEARCH_ERROR = "Invalid search parameters";
    private static final String BODY_ERROR = "Invalid request body";
    private static final String UNAVAILABLE = "External place source unavailable";
    private static final ExternalDestinationData RS = found("1", "Gramado", "Gramado", "Rio Grande do Sul", "BR");
    private static final ExternalDestinationData SOBRADINHO = found("2", "Gramado", "Sobradinho", "Rio Grande do Sul", "BR");
    private static final ExternalDestinationData SC = found("3", "Gramado", "Seara", "Santa Catarina", "BR");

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

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private JsonMapper json;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @MockitoBean private FirebaseTokenService tokens;
    @MockitoBean private DestinationClient provider;
    @MockitoBean private ExternalPlaceClient attractions;

    private static ExternalDestinationData found(String id, String name, String municipality, String region, String country) {
        return new ExternalDestinationData(id, name, municipality, region, country,
                new BigDecimal("-29.37861"), new BigDecimal("-50.87389"));
    }

    @BeforeEach
    void prepare() throws Exception {
        jdbc.execute("TRUNCATE users, auth, destinations, places CASCADE");
        register("owner");
        register("other");
        when(tokens.validate("missing")).thenReturn(new AuthenticatedUser("missing", "missing@example.invalid"));
    }

    private void register(String uid) throws Exception {
        when(tokens.validate(uid)).thenReturn(new AuthenticatedUser(uid, uid + "@example.invalid"));
        send(post("/auth/register"), uid, """
                {"uuid":"%s","username":"%s","name":"Traveler","termsOfUseVersion":"1.0","privacyPolicyVersion":"1.0"}
                """.formatted(uid, uid)).andExpect(status().isCreated());
    }

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                               String token, String body) throws Exception {
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }

    /** Pairs of parameter name and value. */
    private ResultActions searchAs(String token, String... parameters) throws Exception {
        var request = get("/destinations");
        for (int index = 0; index < parameters.length; index += 2) {
            request.param(parameters[index], parameters[index + 1]);
        }
        return send(request, token, null);
    }

    private ResultActions search(String... parameters) throws Exception {
        return searchAs("owner", parameters);
    }

    private ResultActions save(String body) throws Exception {
        return send(post("/destinations"), "owner", body);
    }

    private static String choice(String externalId) {
        return "{\"source\":\"GEONAMES\",\"externalId\":\"" + externalId + "\"}";
    }

    private static String manual(String name) {
        return "{\"name\":\"" + name + "\",\"countryCode\":\"BR\",\"latitude\":-7.1,\"longitude\":-35.1}";
    }

    private UUID idOf(ResultActions actions) throws Exception {
        return UUID.fromString(json.readTree(actions.andReturn().getResponse().getContentAsString()).get("id").asString());
    }

    private UUID saved(ExternalDestinationData destination) throws Exception {
        when(provider.findById(destination.externalId())).thenReturn(Optional.of(destination));
        return idOf(save(choice(destination.externalId())).andExpect(status().isOk()));
    }

    private int count(String sql, Object... arguments) {
        return jdbc.queryForObject(sql, Integer.class, arguments);
    }

    private int destinations() {
        return count("SELECT count(*) FROM destinations");
    }

    // RF-01

    @Test
    void search_providerOptions_shouldReturnEveryFieldWithHomonymsApart() throws Exception {
        when(provider.search("Gramado", null)).thenReturn(List.of(RS, SOBRADINHO, SC));
        search("query", " Gramado ").andExpect(status().isOk())
                .andExpect(jsonPath("$[0].length()").value(10))
                .andExpect(content().json("""
                        [{"id":null,"source":"GEONAMES","externalId":"1","name":"Gramado","municipality":"Gramado",
                          "region":"Rio Grande do Sul","country":"Brazil","countryCode":"BR",
                          "latitude":-29.37861,"longitude":-50.87389},
                         {"externalId":"2","municipality":"Sobradinho","region":"Rio Grande do Sul"},
                         {"externalId":"3","municipality":"Seara","region":"Santa Catarina"}]
                        """));
    }

    @Test
    void search_invalidParameters_shouldReturn400WithoutCallingProvider() throws Exception {
        String[][] invalid = {{}, {"query", "gr"}, {"query", "  gr  "}, {"query", "   "}, {"query", "x".repeat(101)},
                {"query", "gramado", "country", "B"}, {"query", "gramado", "country", "BRA"},
                {"query", "gramado", "country", "12"}, {"query", "gramado", "country", "  "},
                {"query", "gramado", "more", "1"}, {"query", "gramado", "more", "yes"}};
        for (String[] parameters : invalid) {
            search(parameters).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(SEARCH_ERROR));
        }
        verifyNoInteractions(provider);
    }

    @Test
    void search_acceptedLimitsAndEquivalentParameters_shouldReachTheProvider() throws Exception {
        search("query", "gra").andExpect(status().isOk()).andExpect(content().json("[]"));
        search("query", " " + "x".repeat(100) + " ").andExpect(status().isOk());
        search("query", "natal", "country", "br", "more", "TRUE").andExpect(status().isOk());
        search("query", "recife", "country", "", "more", "").andExpect(status().isOk());
        verify(provider).search("gra", null);
        verify(provider).search("x".repeat(100), null);
        verify(provider).search("natal", "BR");
        verify(provider).search("recife", null);
    }

    @Test
    void search_unknownCountry_shouldReturnEmptyWithoutCallingProvider() throws Exception {
        search("query", "gramado", "country", "ZZ").andExpect(status().isOk()).andExpect(content().json("[]"));
        verifyNoInteractions(provider);
    }

    // RF-02 and RF-13

    @Test
    void search_providerCountry_shouldUseTheReferenceNameAndDropUnknownOnes() throws Exception {
        when(provider.search("york", null)).thenReturn(List.of(
                found("10", "Nova Iorque", null, null, "US"), found("11", "Lost York", null, null, "ZZ")));
        search("query", "york").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].countryCode").value("US"))
                .andExpect(jsonPath("$[0].country").value("United States"))
                .andExpect(jsonPath("$[0].municipality").isEmpty());
    }

    // RF-03

    @Test
    void search_repeated_shouldUseMemoryPerTextAndCountryRegardlessOfMore() throws Exception {
        when(provider.search(anyString(), any())).thenReturn(List.of(RS));
        search("query", "gramado").andExpect(status().isOk());
        search("query", " GRAMADO ", "more", "true").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        verify(provider, times(1)).search(anyString(), any());
        search("query", "gramado", "country", "BR").andExpect(status().isOk());
        verify(provider, times(2)).search(anyString(), any());
    }

    // RF-04

    @Test
    void search_savedDestination_shouldAnswerFromDatabaseUntilMoreIsRequested() throws Exception {
        UUID id = saved(RS);
        search("query", "GRAM").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id.toString())).andExpect(jsonPath("$[0].country").value("Brazil"))
                .andExpect(jsonPath("$[0].source").value("GEONAMES"));
        verify(provider, never()).search(anyString(), any());

        when(provider.search("GRAM", null)).thenReturn(List.of(RS, SOBRADINHO, SC));
        search("query", "GRAM", "more", "true").andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(id.toString())).andExpect(jsonPath("$[1].id").isEmpty())
                .andExpect(jsonPath("$[2].id").isEmpty());

        UUID second = saved(SOBRADINHO);
        search("query", "GRAM", "more", "true").andExpect(jsonPath("$[1].id").value(second.toString()));
        verify(provider, times(1)).search(anyString(), any());
    }

    @Test
    void search_database_shouldRespectCountryAccentsWildcardsAndOrder() throws Exception {
        saved(found("1", "São Paulo", null, null, "BR"));
        saved(found("2", "São Paulo", "Penela", "Coimbra", "PT"));
        saved(found("3", "São Paulo", "Góis", "Coimbra", "PT"));
        saved(found("4", "São Paulo", "Centro", "Açores", "PT"));
        saved(found("5", "São Pedro", null, null, "BR"));
        saved(found("6", "100% Natural", null, null, "BR"));

        search("query", "são").andExpect(jsonPath("$[*].externalId").value(
                org.hamcrest.Matchers.contains("4", "3", "2", "1", "5")));
        search("query", "são", "country", "br").andExpect(jsonPath("$[*].externalId").value(
                org.hamcrest.Matchers.contains("1", "5")));
        search("query", "100%").andExpect(jsonPath("$.length()").value(1));
        verify(provider, never()).search(anyString(), any());

        for (String text : List.of("sao", "s_o", "%Paulo", "Paulo")) {
            search("query", text).andExpect(content().json("[]"));
            verify(provider).search(text, null);
        }
    }

    @Test
    void search_manySavedDestinations_shouldReturnAtMostTen() throws Exception {
        for (int index = 1; index <= 11; index++) {
            saved(found(String.valueOf(index), "Santa Cruz " + index, null, null, "BR"));
        }
        search("query", "santa").andExpect(jsonPath("$.length()").value(10));
    }

    @Test
    void search_providerUnavailable_shouldFailOnlyWhenItIsNeeded() throws Exception {
        saved(RS);
        when(provider.search("natal", null)).thenReturn(List.of(found("7", "Natal", null, null, "BR")));
        search("query", "natal").andExpect(status().isOk());
        when(provider.search(anyString(), any())).thenThrow(new ExternalPlaceException(SOURCE_UNAVAILABLE));

        search("query", "gramado").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        search("query", "natal").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        search("query", "recife").andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(UNAVAILABLE));
        search("query", "gramado", "more", "true").andExpect(status().isServiceUnavailable());
    }

    // RF-05 and RF-06

    @Test
    void create_providerOption_shouldStoreProviderDataAndReuseTheRow() throws Exception {
        when(provider.findById("1")).thenReturn(Optional.of(RS));
        String body = """
                {"source":"GEONAMES","externalId":"1","name":"Outro nome","latitude":0,"longitude":0,"countryCode":"PT"}
                """;
        UUID id = idOf(save(body).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$.name").value("Gramado")).andExpect(jsonPath("$.municipality").value("Gramado"))
                .andExpect(jsonPath("$.region").value("Rio Grande do Sul")).andExpect(jsonPath("$.countryCode").value("BR")));
        assertThat(count("""
                SELECT count(*) FROM destinations WHERE id=? AND source='GEONAMES' AND external_id='1'
                AND latitude=-29.37861 AND longitude=-50.87389 AND created_by IS NULL
                """, id)).isOne();

        when(provider.findById("1")).thenThrow(new ExternalPlaceException(SOURCE_UNAVAILABLE));
        assertThat(idOf(save(choice("1")).andExpect(status().isOk()))).isEqualTo(id);
        verify(provider, times(1)).findById("1");
        assertThat(destinations()).isOne();
    }

    @Test
    void create_invalidProviderReference_shouldReturn400WithoutCallingProvider() throws Exception {
        for (String body : List.of(choice("abc"), choice(" 123"), choice("0123"), choice("0"), choice("-1"),
                "{\"externalId\":\"1\"}", "{\"source\":\"geonames\",\"externalId\":\"1\"}",
                "{\"source\":\"FOURSQUARE\",\"externalId\":\"1\"}")) {
            save(body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(BODY_ERROR));
        }
        verifyNoInteractions(provider);
        assertThat(destinations()).isZero();
    }

    @Test
    void create_missingOrUnavailableOption_shouldNotSave() throws Exception {
        when(provider.findById("8")).thenReturn(Optional.empty());
        when(provider.findById("9")).thenReturn(Optional.of(found("9", "Lost", null, null, "ZZ")));
        for (String id : List.of("8", "9")) {
            save(choice(id)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Destination not found"));
        }
        when(provider.findById("10")).thenThrow(new ExternalPlaceException(SOURCE_UNAVAILABLE));
        save(choice("10")).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.message").value(UNAVAILABLE));
        assertThat(destinations()).isZero();
    }

    // RF-12

    @Test
    void create_manual_shouldCleanAndStoreTypedDataWithItsAuthor() throws Exception {
        for (String externalId : List.of("", "\"externalId\":null,", "\"externalId\":\"\",", "\"externalId\":\"  \",")) {
            save("{" + externalId + """
                    "source":"GEONAMES","name":" Vila Nova ","municipality":"  ","region":" Paraíba ","countryCode":"br",
                    "latitude":-29.37861049,"longitude":180}
                    """).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Vila Nova"))
                    .andExpect(jsonPath("$.municipality").isEmpty()).andExpect(jsonPath("$.region").value("Paraíba"))
                    .andExpect(jsonPath("$.countryCode").value("BR"));
        }
        // Equal manual destinations are separate rows.
        assertThat(count("""
                SELECT count(*) FROM destinations d JOIN users u ON u.id = d.created_by WHERE d.source='MANUAL'
                AND d.external_id IS NULL AND d.name='Vila Nova' AND d.municipality IS NULL
                AND d.latitude=-29.378610 AND d.longitude=180 AND u.username='owner'
                """)).isEqualTo(4);
        verifyNoInteractions(provider);
    }

    @Test
    void create_manualTextLimit_shouldAccept120AndReject121() throws Exception {
        String body = "{\"name\":\"%s\",\"municipality\":\"%s\",\"region\":\"%s\",\"countryCode\":\"BR\",\"latitude\":0,\"longitude\":0}";
        String limit = "x".repeat(120);
        String above = "x".repeat(121);
        save(body.formatted(" " + limit + " ", limit, limit)).andExpect(status().isOk());
        for (String invalid : List.of(body.formatted(above, limit, limit), body.formatted(limit, above, limit),
                body.formatted(limit, limit, above))) {
            save(invalid).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(BODY_ERROR));
        }
        assertThat(destinations()).isOne();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"name\":\" \",\"countryCode\":\"BR\",\"latitude\":0,\"longitude\":0}",
            "{\"name\":\"Vila\",\"latitude\":0,\"longitude\":0}",
            "{\"name\":\"Vila\",\"countryCode\":\"ZZ\",\"latitude\":0,\"longitude\":0}",
            "{\"name\":\"Vila\",\"countryCode\":\"BRA\",\"latitude\":0,\"longitude\":0}",
            "{\"name\":\"Vila\",\"countryCode\":\"BR\",\"longitude\":0}",
            "{\"name\":\"Vila\",\"countryCode\":\"BR\",\"latitude\":0}",
            "{\"name\":\"Vila\",\"countryCode\":\"BR\",\"latitude\":90.0000001,\"longitude\":0}",
            "{\"name\":\"Vila\",\"countryCode\":\"BR\",\"latitude\":0,\"longitude\":-181}"})
    void create_invalidManual_shouldReturn400WithoutSaving(String body) throws Exception {
        save(body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(BODY_ERROR));
        assertThat(destinations()).isZero();
    }

    @Test
    void search_manualDestination_shouldBelongOnlyToItsAuthor() throws Exception {
        UUID id = idOf(save(manual("Gramado da Serra")).andExpect(status().isOk()));
        search("query", "gramado").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id.toString())).andExpect(jsonPath("$[0].source").value("MANUAL"))
                .andExpect(jsonPath("$[0].externalId").isEmpty());
        verify(provider, never()).search(anyString(), any());

        when(provider.search("gramado", null)).thenReturn(List.of(RS));
        searchAs("other", "query", "gramado").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].externalId").value("1"));
    }

    @Test
    void deleteAuthor_shouldKeepManualDestinationUsedByAnotherTrip() throws Exception {
        UUID id = idOf(save(manual("Vila Nova")).andExpect(status().isOk()));
        createTrip("other", id).andExpect(status().isCreated());
        jdbc.update("DELETE FROM users WHERE username='owner'");
        assertThat(count("SELECT count(*) FROM destinations WHERE id=? AND created_by IS NULL", id)).isOne();
        assertThat(count("SELECT count(*) FROM trips WHERE destination_id=?", id)).isOne();
        searchAs("other", "query", "vila nova").andExpect(content().json("[]"));
    }

    // RF-07 to RF-09

    private ResultActions createTrip(String token, UUID destination) throws Exception {
        return send(post("/trips"), token, """
                {"name":"Viagem","startDate":"2030-01-10","endDate":"2030-01-12","destinationId":%s}
                """.formatted(destination == null ? "null" : "\"" + destination + "\""));
    }

    @Test
    void trip_destination_shouldAppearInEveryResponseAndChangeWithoutTouchingThePlanning() throws Exception {
        UUID first = saved(RS);
        UUID second = saved(SC);
        UUID trip = idOf(createTrip("owner", first).andExpect(status().isCreated())
                .andExpect(jsonPath("$.destination.length()").value(5))
                .andExpect(jsonPath("$.destination.id").value(first.toString()))
                .andExpect(jsonPath("$.destination.municipality").value("Gramado")));
        assertThat(count("SELECT count(*) FROM itineraries")).isZero();

        UUID day = jdbc.queryForObject("SELECT id FROM itinerary_days WHERE day='2030-01-10'", UUID.class);
        jdbc.update("INSERT INTO itineraries(trip_id,destination_id,name,start_date,end_date) VALUES (?,?,'Stop','2030-01-10','2030-01-11')", trip, first);
        jdbc.update("INSERT INTO places(name,source,destination_id) VALUES ('Museum','test',?)", first);
        jdbc.update("INSERT INTO cart_items(trip_id,place_id,name,duration_minutes) SELECT ?,id,'Museum',60 FROM places", trip);
        jdbc.update("INSERT INTO activities(itinerary_day_id,name,starts_at,duration_minutes) VALUES (?,'Walk','10:00',60)", day);
        String snapshot = planning();

        send(patch("/trips/" + trip), "owner", "{\"destinationId\":\"" + second + "\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.destination.region").value("Santa Catarina"));
        assertThat(planning()).isEqualTo(snapshot);

        send(patch("/trips/" + trip), "owner", "{\"destinationId\":null}").andExpect(status().isOk())
                .andExpect(jsonPath("$.destination.id").value(second.toString()));
        send(get("/trips/" + trip), "owner", null).andExpect(jsonPath("$.destination.id").value(second.toString()));
        send(get("/trips"), "owner", null).andExpect(jsonPath("$.content[0].destination.id").value(second.toString()));
    }

    private String planning() {
        return jdbc.queryForObject("""
                SELECT (SELECT string_agg(i::text, ';') FROM itineraries i) || (SELECT string_agg(c::text, ';') FROM cart_items c)
                    || (SELECT string_agg(d::text, ';' ORDER BY d.day) FROM itinerary_days d)
                    || (SELECT string_agg(a::text, ';') FROM activities a) || (SELECT string_agg(p::text, ';') FROM places p)
                """, String.class);
    }

    @Test
    void trip_unknownDestination_shouldChangeNothingAndReportPeriodFirst() throws Exception {
        UUID unknown = UUID.randomUUID();
        createTrip("owner", unknown).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Destination not found"));
        assertThat(count("SELECT count(*) FROM trips")).isZero();
        send(post("/trips"), "owner", """
                {"name":"Viagem","startDate":"2030-01-12","endDate":"2030-01-10","destinationId":"%s"}
                """.formatted(unknown)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("End date cannot be before start date"));
        send(post("/trips"), "owner", """
                {"name":"Viagem","startDate":"2030-01-10","endDate":"2030-01-12","destinationId":"invalid"}
                """).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(BODY_ERROR));

        when(provider.search(anyString(), any())).thenThrow(new ExternalPlaceException(SOURCE_UNAVAILABLE));
        UUID trip = idOf(createTrip("owner", null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.destination").isEmpty()));
        String change = "{\"name\":\"Outro\",\"startDate\":\"2030-01-11\",\"endDate\":\"%s\",\"destinationId\":\"" + unknown + "\"}";
        send(patch("/trips/" + trip), "owner", change.formatted("2030-01-13")).andExpect(status().isNotFound());
        send(patch("/trips/" + trip), "owner", change.formatted("2030-01-01")).andExpect(status().isBadRequest());
        send(patch("/trips/" + trip), "other", change.formatted("2030-01-13")).andExpect(status().isForbidden());
        send(get("/trips/" + trip), "owner", null).andExpect(jsonPath("$.name").value("Viagem"))
                .andExpect(jsonPath("$.startDate").value("2030-01-10")).andExpect(jsonPath("$.destination").isEmpty());
        send(get("/trips"), "owner", null).andExpect(jsonPath("$.content[0].destination").isEmpty());
        assertThat(count("SELECT count(*) FROM itinerary_days WHERE trip_id=?", trip)).isEqualTo(3);
    }

    // RF-10 and RF-11

    @Test
    void newUser_shouldReachTheExploreFeedAndLinkImportedPlaces() throws Exception {
        when(provider.search("gramado", null)).thenReturn(List.of(RS));
        search("query", "gramado").andExpect(jsonPath("$[0].id").isEmpty());
        UUID destination = saved(RS);
        UUID trip = idOf(createTrip("owner", destination).andExpect(status().isCreated()));
        var attraction = new ExternalPlaceData("lake", "Lago Negro", null, null, null, null, List.of(), null, null,
                null, null, null, null, null);
        var aroundDestination = ExternalPlaceSearchQuery.byCoordinates(
                new BigDecimal("-29.378610"), new BigDecimal("-50.873890"), null, List.of(), null);
        when(attractions.searchPlaces(aroundDestination)).thenReturn(List.of(attraction));
        when(attractions.findByExternalId("lake")).thenReturn(Optional.of(attraction));

        send(get("/trips/" + trip + "/explore"), "owner", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Lago Negro"))
                .andExpect(jsonPath("$[0].source").value("FOURSQUARE"))
                .andExpect(jsonPath("$[0].externalId").value("lake"));
        String detailPath = "/places/external/FOURSQUARE/lake";
        send(get(detailPath), "owner", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.placeId").isEmpty());
        assertThat(count("SELECT count(*) FROM places WHERE external_id='lake'")).isZero();
        send(post("/trips/" + trip + "/cart-items"), "owner", """
                {"source":"FOURSQUARE","externalId":"lake","durationMinutes":60}
                """).andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("SELECT destination_id FROM places WHERE external_id='lake'", UUID.class))
                .isEqualTo(destination);
        UUID placeId = jdbc.queryForObject("SELECT id FROM places WHERE external_id='lake'", UUID.class);
        send(get(detailPath), "owner", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.placeId").value(placeId.toString()));
        send(get("/places/" + placeId), "owner", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.placeId").value(placeId.toString()));
    }

    // RNF-01

    @Test
    void routes_shouldCheckTokenBodyProfileAndFieldsInThisOrder() throws Exception {
        mvc.perform(get("/destinations").param("query", "gramado")).andExpect(status().isUnauthorized());
        mvc.perform(post("/destinations")).andExpect(status().isUnauthorized());
        for (String body : new String[]{"{", "{\"externalId\":\"1\",\"latitude\":\"abc\"}", "{\"externalId\":{}}"}) {
            send(post("/destinations"), "missing", body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(BODY_ERROR));
        }
        send(post("/destinations"), "missing", null).andExpect(status().isBadRequest());
        jdbc.update("UPDATE users SET status='SUSPENDED' WHERE username='other'");
        for (String query : List.of("gr", "gramado")) {
            searchAs("missing", "query", query).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("User profile not found"));
            searchAs("other", "query", query).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("User is suspended"));
        }
        for (String body : List.of("{}", choice("1"))) {
            send(post("/destinations"), "missing", body).andExpect(status().isNotFound());
            send(post("/destinations"), "other", body).andExpect(status().isForbidden());
        }
        verifyNoInteractions(provider);
    }

    // RNF-02

    @Test
    void create_concurrentEqualChoices_shouldReturnTheSameRow() throws Exception {
        var barrier = new CyclicBarrier(2);
        when(provider.findById("1")).thenAnswer(call -> {
            barrier.await(15, TimeUnit.SECONDS); // Both requests have already missed the row in the database.
            return Optional.of(RS);
        });
        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<UUID> choose = () -> idOf(save(choice("1")).andExpect(status().isOk()));
            var results = executor.invokeAll(List.of(choose, choose), 30, TimeUnit.SECONDS);
            assertThat(results.get(0).get()).isEqualTo(results.get(1).get());
        } finally {
            executor.shutdownNow();
        }
        assertThat(destinations()).isOne();
    }

    // RNF-03

    @Test
    void provider_shouldBeCalledOutsideTransactions() throws Exception {
        when(provider.search(anyString(), any())).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return List.of(RS);
        });
        when(provider.findById("1")).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return Optional.of(RS);
        });
        search("query", "gramado").andExpect(status().isOk());
        save(choice("1")).andExpect(status().isOk());
        verify(provider).search("gramado", null);
        verify(provider).findById("1");
    }

    // RNF-05

    @Test
    void listTrips_shouldNotQueryDestinationsPerTrip() throws Exception {
        for (int index = 1; index <= 11; index++) {
            createTrip("owner", saved(found(String.valueOf(index), "City " + index, null, null, "BR")))
                    .andExpect(status().isCreated());
        }
        assertThat(queriesToList(10)).isEqualTo(queriesToList(1));
    }

    private long queriesToList(int size) throws Exception {
        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        send(get("/trips").param("size", String.valueOf(size)), "owner", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(size))
                .andExpect(jsonPath("$.content[0].destination.name").isNotEmpty());
        return statistics.getPrepareStatementCount();
    }
}

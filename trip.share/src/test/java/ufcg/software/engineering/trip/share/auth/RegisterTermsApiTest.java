package ufcg.software.engineering.trip.share.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.FirebaseTokenService;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:register-terms-api;DB_CLOSE_DELAY=-1;NON_KEYWORDS=DAY")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RegisterTermsApiTest {
    private static final String TERMS = "termsOfUseVersion";
    private static final String PRIVACY = "privacyPolicyVersion";
    private static final String TERMS_ERROR = "Current terms must be accepted";
    private static final String BODY_ERROR = "Invalid request body";
    private static final String DUPLICATE_ERROR = "UID, email or username already registered";

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private FirebaseTokenService tokenService;

    @BeforeEach
    void prepare() {
        jdbc.update("DELETE FROM users");
        jdbc.update("DELETE FROM auth");
        authenticateAs("firebase-uid", "user@example.invalid");
    }

    private void authenticateAs(String uid, String email) {
        when(tokenService.validate("valid-token")).thenReturn(new AuthenticatedUser(uid, email));
    }

    /** Valid body as raw JSON values, so tests can replace a field with any JSON type or remove it. */
    private static Map<String, String> validBody() {
        var body = new LinkedHashMap<String, String>();
        body.put("uuid", "\"firebase-uid\"");
        body.put("username", "\"traveler\"");
        body.put("name", "\"Test User\"");
        body.put(TERMS, "\"1.0\"");
        body.put(PRIVACY, "\"1.0\"");
        return body;
    }

    private ResultActions register(Map<String, String> body) throws Exception {
        String json = body.entrySet().stream().map(field -> "\"" + field.getKey() + "\":" + field.getValue())
                .collect(Collectors.joining(",", "{", "}"));
        return mvc.perform(post("/auth/register").header("Authorization", "Bearer valid-token")
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private void assertRejected(Map<String, String> body, String message) throws Exception {
        register(body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(message));
        for (String table : List.of("auth", "users", "terms_acceptances")) {
            assertThat(count(table)).as(table).isZero();
        }
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    @Test
    void register_currentVersions_shouldRecordOneAcceptancePerDocument() throws Exception {
        Instant before = Instant.now().minusSeconds(1);

        register(validBody()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(13))
                .andExpect(jsonPath("$." + TERMS).doesNotExist())
                .andExpect(jsonPath("$." + PRIVACY).doesNotExist());

        assertThat(jdbc.queryForList("""
                SELECT t.document || ':' || t.version FROM terms_acceptances t JOIN users u ON u.id = t.user_id
                WHERE u.username = 'traveler'
                """, String.class)).containsExactlyInAnyOrder("TERMS_OF_USE:1.0", "PRIVACY_POLICY:1.0");
        assertThat(jdbc.query("SELECT accepted_at FROM terms_acceptances",
                (row, index) -> row.getTimestamp(1).toInstant()))
                .hasSize(2).allSatisfy(date -> assertThat(date).isBetween(before, Instant.now().plusSeconds(1)));
    }

    static Stream<Arguments> unacceptedVersions() {
        // Java null removes the field; the others are raw JSON values. Scalars are converted to text.
        return Stream.of(TERMS, PRIVACY).flatMap(field ->
                Stream.of(null, "null", "\"\"", "\"0.9\"", "\" 1.0 \"", "true", "1")
                        .map(value -> Arguments.of(field, value)));
    }

    @ParameterizedTest
    @MethodSource("unacceptedVersions")
    void register_missingOrDifferentVersion_shouldReturnTermsErrorWithoutWrites(String field, String value)
            throws Exception {
        var body = validBody();
        body.remove(field);
        if (value != null) {
            body.put(field, value);
        }
        assertRejected(body, TERMS_ERROR);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            TERMS + "|{}", TERMS + "|[\"1.0\"]", PRIVACY + "|{}", PRIVACY + "|[\"1.0\"]"})
    void register_structuredVersion_shouldReturnBodyErrorWithoutWrites(String field, String value) throws Exception {
        var body = validBody();
        body.put(field, value);
        assertRejected(body, BODY_ERROR);
    }

    @Test
    void register_numericVersionWithSameText_shouldBeAccepted() throws Exception {
        var body = validBody();
        body.put(TERMS, "1.0");
        body.put(PRIVACY, "1.0");
        register(body).andExpect(status().isCreated());
        assertThat(count("terms_acceptances")).isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource({
            "firebase-uid, second, second@example.invalid",
            "second-uid, second, USER@EXAMPLE.INVALID",
            "second-uid, TRAVELER, second@example.invalid"})
    void register_singleDuplicatedValue_shouldReturn409WithoutNewAcceptances(String uid, String username, String email)
            throws Exception {
        register(validBody()).andExpect(status().isCreated());
        authenticateAs(uid, email);
        var body = validBody();
        body.put("uuid", "\"" + uid + "\"");
        body.put("username", "\"" + username + "\"");

        register(body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(DUPLICATE_ERROR));

        assertThat(count("users")).isEqualTo(1);
        assertThat(count("terms_acceptances")).isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource({"bio, 501", "hometown, 121"})
    void register_profileTextAboveLimit_shouldReturnBodyErrorWithoutWrites(String field, int length) throws Exception {
        var body = validBody();
        body.put(field, "\"" + "x".repeat(length) + "\"");
        assertRejected(body, BODY_ERROR);
    }

    @Test
    void register_profileTextAtLimit_shouldBeAccepted() throws Exception {
        var body = validBody();
        body.put("bio", "\"" + "x".repeat(500) + "\"");
        body.put("hometown", "\"" + "x".repeat(120) + "\"");
        register(body).andExpect(status().isCreated());
    }

    @Test
    void register_invalidBodyAndMissingTerms_shouldReportBodyFirst() throws Exception {
        var body = validBody();
        body.remove(TERMS);
        body.put("bio", "\"" + "x".repeat(501) + "\"");
        assertRejected(body, BODY_ERROR);
    }

    @Test
    void register_missingTermsAndDuplicatedUsername_shouldReportTermsFirst() throws Exception {
        register(validBody()).andExpect(status().isCreated());
        authenticateAs("second-uid", "second@example.invalid");
        var body = validBody();
        body.put("uuid", "\"second-uid\"");
        body.remove(TERMS);

        register(body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(TERMS_ERROR));
        assertThat(count("users")).isEqualTo(1);
    }

    @Test
    void register_mismatchedUidAndMissingTerms_shouldReportUidFirst() throws Exception {
        var body = validBody();
        body.put("uuid", "\"another-uid\"");
        body.remove(TERMS);
        register(body).andExpect(status().isUnauthorized());
        assertThat(count("auth")).isZero();
    }
}

package ufcg.software.engineering.trip.share.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.FirebaseTokenService;

/** Each document uses its own configured version instead of the default. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:register-configured-terms;DB_CLOSE_DELAY=-1;NON_KEYWORDS=DAY",
        "APP_LEGAL_TERMS_OF_USE_VERSION=2.0",
        "APP_LEGAL_PRIVACY_POLICY_VERSION=3.0"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RegisterConfiguredTermsApiTest {
    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private FirebaseTokenService tokenService;

    private int register(String terms, String privacy) throws Exception {
        when(tokenService.validate("valid-token"))
                .thenReturn(new AuthenticatedUser("firebase-uid", "user@example.invalid"));
        return mvc.perform(post("/auth/register").header("Authorization", "Bearer valid-token")
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"uuid":"firebase-uid","username":"traveler","name":"Test User",
                         "termsOfUseVersion":"%s","privacyPolicyVersion":"%s"}
                        """.formatted(terms, privacy))).andReturn().getResponse().getStatus();
    }

    @Test
    void register_configuredVersions_shouldReplaceDefaultAndStayIndependent() throws Exception {
        assertThat(register("1.0", "1.0")).isEqualTo(400);
        assertThat(register("3.0", "2.0")).isEqualTo(400);
        assertThat(register("2.0", "3.0")).isEqualTo(201);
        assertThat(jdbc.queryForList("SELECT document || ':' || version FROM terms_acceptances", String.class))
                .containsExactlyInAnyOrder("TERMS_OF_USE:2.0", "PRIVACY_POLICY:3.0");
    }
}

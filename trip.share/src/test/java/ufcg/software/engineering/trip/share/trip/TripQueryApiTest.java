package ufcg.software.engineering.trip.share.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.FirebaseTokenService;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:trip-query-api;DB_CLOSE_DELAY=-1;NON_KEYWORDS=DAY")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TripQueryApiTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean FirebaseTokenService tokens;

    @BeforeEach
    void prepare() throws Exception {
        for (String table : new String[]{"activities", "itinerary_days", "itineraries", "trips", "users", "auth"}) {
            jdbc.update("DELETE FROM " + table);
        }
        register("owner");
        register("other");
        when(tokens.validate("missing")).thenReturn(new AuthenticatedUser("missing", "missing@example.invalid"));
        when(tokens.validate("invalid")).thenThrow(new BadCredentialsException("Invalid Firebase token"));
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

    private UUID insertTrip(String owner, String suffix, String date) {
        UUID id = UUID.fromString("40000000-0000-0000-0000-" + suffix);
        UUID user = jdbc.queryForObject("SELECT id FROM users WHERE username=?", UUID.class, owner);
        jdbc.update("""
                INSERT INTO trips (id,user_id,name,origin,start_date,end_date,created_at,updated_at,version)
                VALUES (?,?,'Viagem','Recife',?,?,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,0)
                """, id, user, LocalDate.parse(date), LocalDate.parse(date).plusDays(2));
        return id;
    }

    private ResultActions query(String path, String token) throws Exception {
        var request = get(path);
        if (token != null) request.header("Authorization", "Bearer " + token);
        return mvc.perform(request);
    }

    @Test
    void listTrips_ownTripsOrderedByDateAndId_shouldPaginateWithoutOtherOwners() throws Exception {
        insertTrip("owner", "000000000003", "2030-01-01");
        UUID second = insertTrip("owner", "000000000002", "2030-02-01");
        UUID first = insertTrip("owner", "000000000001", "2030-02-01");
        insertTrip("other", "000000000004", "2031-01-01");

        query("/trips", "owner").andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(3))
                .andExpect(jsonPath("$.content[0].id").value(first.toString()))
                .andExpect(jsonPath("$.content[1].id").value(second.toString()))
                .andExpect(jsonPath("$.content[0].name").value("Viagem"))
                .andExpect(jsonPath("$.content[0].origin").value("Recife"))
                .andExpect(jsonPath("$.content[0].startDate").value("2030-02-01"))
                .andExpect(jsonPath("$.content[0].endDate").value("2030-02-03"))
                .andExpect(jsonPath("$.content[0].durationDays").value(3))
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.last").value(true));
        query("/trips?page=1&size=1", "owner").andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(second.toString()))
                .andExpect(jsonPath("$.page").value(1)).andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalPages").value(3)).andExpect(jsonPath("$.last").value(false));
        query("/trips?page=2147483647&size=101", "owner").andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100)).andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void listTrips_emptyAndInvalidPagination_shouldKeepExistingEnvelope() throws Exception {
        query("/trips", "owner").andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0)).andExpect(jsonPath("$.totalPages").value(0))
                .andExpect(jsonPath("$.last").value(true));
        for (String parameter : new String[]{"page=-1", "size=0", "size=-1", "page=invalid"}) {
            query("/trips?" + parameter, "owner").andExpect(status().isBadRequest());
        }
    }

    @Test
    void getTrip_afterCreateAndEdit_shouldReturnPersistedFieldsWithoutChildren() throws Exception {
        mvc.perform(post("/trips").header("Authorization", "Bearer owner").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Original","origin":"Recife","startDate":"2030-01-01","endDate":"2030-01-03"}
                                """))
                .andExpect(status().isCreated());
        UUID trip = jdbc.queryForObject("SELECT id FROM trips", UUID.class);
        UUID owner = jdbc.queryForObject("SELECT id FROM users WHERE username='owner'", UUID.class);
        query("/trips/" + trip, "owner").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Original")).andExpect(jsonPath("$.durationDays").value(3));
        mvc.perform(patch("/trips/" + trip).header("Authorization", "Bearer owner").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":" Atualizada ","endDate":"2030-01-04"}
                                """))
                .andExpect(status().isOk());
        query("/trips/" + trip, "owner").andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(trip.toString())).andExpect(jsonPath("$.userId").value(owner.toString()))
                .andExpect(jsonPath("$.name").value("Atualizada")).andExpect(jsonPath("$.origin").value("Recife"))
                .andExpect(jsonPath("$.startDate").value("2030-01-01")).andExpect(jsonPath("$.endDate").value("2030-01-04"))
                .andExpect(jsonPath("$.durationDays").value(4)).andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty()).andExpect(jsonPath("$.itineraries").doesNotExist())
                .andExpect(jsonPath("$.days").doesNotExist()).andExpect(jsonPath("$.activities").doesNotExist());
        assertThat(jdbc.queryForObject("SELECT name FROM trips WHERE id=?", String.class, trip)).isEqualTo("Atualizada");
    }

    @Test
    void queries_invalidIdentityAndOwnership_shouldRejectIncludingAdmin() throws Exception {
        UUID trip = insertTrip("owner", "000000000001", "2030-01-01");
        for (String path : new String[]{"/trips", "/trips/" + trip}) {
            query(path, null).andExpect(status().isUnauthorized());
            query(path, "invalid").andExpect(status().isUnauthorized());
            query(path, "missing").andExpect(status().isNotFound());
        }
        query("/trips/" + UUID.randomUUID(), "owner").andExpect(status().isNotFound());
        query("/trips/" + trip, "other").andExpect(status().isForbidden());
        jdbc.update("UPDATE users SET role='ADMIN' WHERE username='other'");
        query("/trips/" + trip, "other").andExpect(status().isForbidden());
        jdbc.update("UPDATE users SET status='SUSPENDED' WHERE username='owner'");
        query("/trips", "owner").andExpect(status().isForbidden());
        query("/trips/" + trip, "owner").andExpect(status().isForbidden());
    }
}

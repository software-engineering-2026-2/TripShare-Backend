package ufcg.software.engineering.trip.share.trip;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import ufcg.software.engineering.trip.share.controller.TripCartController;
import ufcg.software.engineering.trip.share.dto.AddCartItemRequest;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionResponse;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionResponse.CartEntry;
import ufcg.software.engineering.trip.share.dto.DailyItineraryResponse;
import ufcg.software.engineering.trip.share.exceptions.ApiExceptionHandler;
import ufcg.software.engineering.trip.share.models.TimeConstraintType;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.TripCartService;

class TripCartControllerTest {
    private static final String PATH = "/trips/{id}/cart-items";
    private static final UUID TRIP_ID = UUID.randomUUID();
    private static final UUID PLACE_ID = UUID.randomUUID();
    private static final UUID DAY_ID = UUID.randomUUID();
    private static final UUID ITEM_ID = UUID.randomUUID();
    private static final AuthenticatedUser OWNER = new AuthenticatedUser("owner", "owner@example.invalid");

    private final TripCartService service = mock(TripCartService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(OWNER, null));
        mvc = standaloneSetup(new TripCartController(service))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @AfterEach
    void clearIdentity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createsGlobalCartEntryWithDocumentedJsonFields() throws Exception {
        var request = new AddCartItemRequest(PLACE_ID, null, null, 60, null, null, null);
        var entry = new CartEntry(ITEM_ID, null, PLACE_ID, "Museu", null, null, null, (short) 60,
                TimeConstraintType.FREE);
        when(service.add(TRIP_ID, request, OWNER)).thenReturn(new CartItemAdditionResponse(entry, null, null, 2));

        mvc.perform(post(PATH, TRIP_ID).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeId\":\"" + PLACE_ID + "\",\"durationMinutes\":60}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cartItem.id").value(ITEM_ID.toString()))
                .andExpect(jsonPath("$.cartItem.dayId").value(nullValue()))
                .andExpect(jsonPath("$.cartItem.timeConstraint").value("FREE"))
                .andExpect(jsonPath("$.unallocatedCount").value(2))
                .andExpect(jsonPath("$.activity").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.revision").doesNotHaveJsonPath());
    }

    @ParameterizedTest
    @ValueSource(strings = {"60.5", "\"60\""})
    void rejectsDurationsNotSentAsIntegers(String value) throws Exception {
        mvc.perform(post(PATH, TRIP_ID).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeId\":\"" + PLACE_ID + "\",\"durationMinutes\":" + value + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request body"));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"24:00\"", "\"\"", "\"10:00:00.1234567\"", "[10, 0]"})
    void rejectsInvalidOrNonStringStartTimes(String value) throws Exception {
        mvc.perform(post(PATH, TRIP_ID).contentType(MediaType.APPLICATION_JSON).content("""
                        {"placeId":"%s","dayId":"%s","durationMinutes":60,"startsAt":%s}
                        """.formatted(PLACE_ID, DAY_ID, value)))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"10:00", "10:00:00", "10:00:00.123456"})
    void forwardsValidLocalStartTime(String value) throws Exception {
        var start = LocalTime.parse(value);
        var request = new AddCartItemRequest(PLACE_ID, null, null, 60, DAY_ID, start, null);
        var entry = new DailyItineraryResponse.Entry(ITEM_ID, PLACE_ID, "Museu", null, null, null, start,
                LocalDate.of(2030, 1, 10).atTime(start).plusMinutes(60), (short) 60, 0, true, null, false,
                TimeConstraintType.FREE, null, null);
        when(service.add(TRIP_ID, request, OWNER)).thenReturn(new CartItemAdditionResponse(null, entry, 1L, 2));

        mvc.perform(post(PATH, TRIP_ID).contentType(MediaType.APPLICATION_JSON).content("""
                        {"placeId":"%s","dayId":"%s","durationMinutes":60,"startsAt":"%s"}
                        """.formatted(PLACE_ID, DAY_ID, value)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.activity.id").value(ITEM_ID.toString()))
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.unallocatedCount").value(2))
                .andExpect(jsonPath("$.cartItem").doesNotHaveJsonPath());
    }
}

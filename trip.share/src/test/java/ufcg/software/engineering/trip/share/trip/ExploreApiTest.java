package ufcg.software.engineering.trip.share.trip;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static ufcg.software.engineering.trip.share.exceptions.ExploreException.Reason.INVALID_CATEGORY;
import static ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException.Reason.SOURCE_UNAVAILABLE;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import ufcg.software.engineering.trip.share.controller.ExploreController;
import ufcg.software.engineering.trip.share.dto.ExploreCardResponse;
import ufcg.software.engineering.trip.share.exceptions.ApiExceptionHandler;
import ufcg.software.engineering.trip.share.exceptions.ExploreException;
import ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException;
import ufcg.software.engineering.trip.share.models.PlaceType;
import ufcg.software.engineering.trip.share.service.AuthenticatedUser;
import ufcg.software.engineering.trip.share.service.ExploreService;

@ExtendWith(MockitoExtension.class)
class ExploreApiTest {
    private static final UUID TRIP_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID STOP_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");
    private static final AuthenticatedUser IDENTITY = new AuthenticatedUser("uid", "owner@example.com");

    @Mock private ExploreService exploreService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var security = SecurityContextHolder.createEmptyContext();
        security.setAuthentication(new UsernamePasswordAuthenticationToken(IDENTITY, null, List.of()));
        SecurityContextHolder.setContext(security);
        mvc = MockMvcBuilders.standaloneSetup(new ExploreController(exploreService))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getTripExplore_withQueryParameters_returnsAnArrayOfCards() throws Exception {
        String category = "4bf58dd8d48988d181941735";
        when(exploreService.getTripExplore(TRIP_ID, STOP_ID, category, IDENTITY)).thenReturn(List.of(
                new ExploreCardResponse("FOURSQUARE", "provider-place", "Museu",
                        List.of(new ExploreCardResponse.Category(category, "Museum")), PlaceType.MUSEUM, null, null,
                        List.of(new ExploreCardResponse.OpeningHour(2, "09:00", "17:00")), null, true, null, true)));

        mvc.perform(get("/trips/{id}/explore", TRIP_ID)
                        .param("itineraryId", STOP_ID.toString()).param("category", category))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].source").value("FOURSQUARE"))
                .andExpect(jsonPath("$[0].externalId").value("provider-place"))
                .andExpect(jsonPath("$[0].categories[0].id").value(category))
                .andExpect(jsonPath("$[0].placeType").value("MUSEUM"))
                .andExpect(jsonPath("$[0].openingHours[0].opensAt").value("09:00"))
                .andExpect(jsonPath("$[0].openingHoursEstimated").value(true))
                .andExpect(jsonPath("$[0].alreadyAdded").value(true));
    }

    @Test
    void getTripExplore_withoutQueryParameters_returnsAnEmptyArray() throws Exception {
        when(exploreService.getTripExplore(TRIP_ID, null, null, IDENTITY)).thenReturn(List.of());

        mvc.perform(get("/trips/{id}/explore", TRIP_ID))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void getTripExplore_withMalformedStopId_returnsBadRequestBeforeServiceCall() throws Exception {
        mvc.perform(get("/trips/{id}/explore", TRIP_ID).param("itineraryId", "invalid"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(exploreService);
    }

    @Test
    void getTripExplore_withInvalidCategory_returnsBadRequest() throws Exception {
        when(exploreService.getTripExplore(TRIP_ID, null, "123,456", IDENTITY))
                .thenThrow(new ExploreException(INVALID_CATEGORY));

        mvc.perform(get("/trips/{id}/explore", TRIP_ID).param("category", "123,456"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid category"));
    }

    @ParameterizedTest
    @CsvSource({
            "DESTINATION_REQUIRED,No searchable destination for this trip",
            "ITINERARY_SELECTION_REQUIRED,Select an itinerary to explore"
    })
    void getTripExplore_withUnresolvedDestination_returnsSpecificConflict(ExploreException.Reason reason,
                                                                            String message) throws Exception {
        when(exploreService.getTripExplore(TRIP_ID, null, null, IDENTITY)).thenThrow(new ExploreException(reason));

        mvc.perform(get("/trips/{id}/explore", TRIP_ID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void getTripExplore_withProviderFailure_returnsUnavailable() throws Exception {
        when(exploreService.getTripExplore(TRIP_ID, null, null, IDENTITY))
                .thenThrow(new ExternalPlaceException(SOURCE_UNAVAILABLE));

        mvc.perform(get("/trips/{id}/explore", TRIP_ID))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("External place source unavailable"));
    }
}

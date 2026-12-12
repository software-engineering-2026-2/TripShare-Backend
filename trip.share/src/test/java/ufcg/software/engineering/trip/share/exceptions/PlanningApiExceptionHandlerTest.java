package ufcg.software.engineering.trip.share.exceptions;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionConflictResponse;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionConflictResponse.Warning;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionConflictResponse.WarningCode;
import ufcg.software.engineering.trip.share.dto.ErrorResponse;

class PlanningApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void explore_withoutUsableDestination_distinguishesMissingFromAmbiguous() {
        var missing = handler.explore(new ExploreException(ExploreException.Reason.DESTINATION_REQUIRED));
        var ambiguous = handler.explore(new ExploreException(ExploreException.Reason.ITINERARY_SELECTION_REQUIRED));

        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(missing.getBody()).isEqualTo(new ErrorResponse(409, "No searchable destination for this trip"));
        assertThat(ambiguous.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(ambiguous.getBody()).isEqualTo(new ErrorResponse(409, "Select an itinerary to explore"));
    }

    @Test
    void cartItem_withUnconfirmedWarnings_returnsRetryInformation() {
        var warnings = List.of(new Warning(WarningCode.DUPLICATE_PLACE, null, List.of()));
        var response = handler.cartItem(new CartItemException(3, "confirmation-value", warnings));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isEqualTo(new CartItemAdditionConflictResponse(
                409, "Cart item warnings require confirmation", 3, "confirmation-value", warnings));
    }
}

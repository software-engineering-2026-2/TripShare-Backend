package ufcg.software.engineering.trip.share.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.UUID;
import ufcg.software.engineering.trip.share.models.CartItem;
import ufcg.software.engineering.trip.share.models.TimeConstraintType;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CartItemAdditionResponse(CartEntry cartItem, DailyItineraryResponse.Entry activity, Long revision,
                                       long unallocatedCount) {
    public record CartEntry(UUID id, UUID dayId, UUID placeId, String name, String description,
                            BigDecimal latitude, BigDecimal longitude, short durationMinutes,
                            TimeConstraintType timeConstraint, LocalTime constraintStart,
                            LocalTime constraintEnd) {
        public static CartEntry from(CartItem item) {
            var constraint = item.getTimeConstraint();
            return new CartEntry(item.getId(), item.getItineraryDay() == null ? null : item.getItineraryDay().getId(),
                    item.getPlace() == null ? null : item.getPlace().getId(), item.getName(), item.getDescription(),
                    item.getLatitude(), item.getLongitude(), item.getDurationMinutes(), constraint.type(),
                    constraint.start(), constraint.end());
        }
    }
}

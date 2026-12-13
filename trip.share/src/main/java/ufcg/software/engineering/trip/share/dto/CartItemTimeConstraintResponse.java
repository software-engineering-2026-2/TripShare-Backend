package ufcg.software.engineering.trip.share.dto;

import java.util.List;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionResponse.CartEntry;

public record CartItemTimeConstraintResponse(CartEntry cartItem, List<WarningCode> warnings) {
    public enum WarningCode {
        OUTSIDE_OPENING_HOURS
    }
}

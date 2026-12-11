package ufcg.software.engineering.trip.share.dto;

import java.util.List;
import java.util.UUID;

public record CartItemAdditionConflictResponse(int status, String message, long revision, String confirmation,
                                               List<Warning> warnings) {
    public enum WarningCode {
        DUPLICATE_PLACE,
        OUTSIDE_DAY_WINDOW,
        OVERLAP
    }

    public record Warning(WarningCode code, UUID dayId, List<Integer> positions) {}
}

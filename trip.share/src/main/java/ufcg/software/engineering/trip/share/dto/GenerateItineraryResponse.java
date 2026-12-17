package ufcg.software.engineering.trip.share.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record GenerateItineraryResponse(long revision, List<DailyItineraryResponse.Day> days,
                                        List<Total> totals, List<Alert> alerts) {
    public record Total(UUID dayId, int visitMinutes, int travelMinutes, long pendingEstimates) {}

    public record Alert(AlertCode code, UUID dayId, String itemName) {}

    public enum AlertCode {
        OUTSIDE_DAY_WINDOW, CONSTRAINT_VIOLATED, ESTIMATE_PENDING, NOT_SCHEDULED
    }

    public record ReplacementConflict(int status, String message, long revision, List<LocalDate> dates) {}
}

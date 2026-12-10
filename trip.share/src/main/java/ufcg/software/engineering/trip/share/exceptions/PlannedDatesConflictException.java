package ufcg.software.engineering.trip.share.exceptions;

import java.time.LocalDate;
import java.util.List;

public class PlannedDatesConflictException extends RuntimeException {
    private final List<LocalDate> dates;

    public PlannedDatesConflictException(List<LocalDate> dates) {
        super("Cannot change trip period: planned days fall outside the new period");
        this.dates = List.copyOf(dates);
    }

    public List<LocalDate> dates() {
        return dates;
    }

    public record Response(int status, String message, List<LocalDate> dates) {}
}

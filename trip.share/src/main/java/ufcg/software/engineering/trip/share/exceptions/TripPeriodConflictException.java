package ufcg.software.engineering.trip.share.exceptions;

import java.util.Collections;
import java.util.List;
import ufcg.software.engineering.trip.share.dto.ItineraryConflict;

public class TripPeriodConflictException extends RuntimeException {
    private final List<ItineraryConflict> conflicts;

    public TripPeriodConflictException(List<ItineraryConflict> conflicts) {
        super("Cannot change trip period: itineraries fall outside the new period");
        this.conflicts = conflicts != null ? Collections.unmodifiableList(conflicts) : List.of();
    }

    public List<ItineraryConflict> getConflicts() {
        return conflicts;
    }
}

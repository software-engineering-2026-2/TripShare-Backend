package ufcg.software.engineering.trip.share.exceptions;

import java.time.LocalDate;
import java.util.List;

public class ItineraryReplacementException extends RuntimeException {
    private final long revision;
    private final List<LocalDate> dates;

    public ItineraryReplacementException(long revision, List<LocalDate> dates) {
        super("Replacing existing itineraries requires confirmation");
        this.revision = revision;
        this.dates = List.copyOf(dates);
    }

    public long revision() {
        return revision;
    }

    public List<LocalDate> dates() {
        return dates;
    }
}

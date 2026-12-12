package ufcg.software.engineering.trip.share.exceptions;

public class ExploreException extends RuntimeException {
    public enum Reason {
        INVALID_CATEGORY,
        DESTINATION_REQUIRED,
        ITINERARY_SELECTION_REQUIRED
    }

    private final Reason reason;

    public ExploreException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}

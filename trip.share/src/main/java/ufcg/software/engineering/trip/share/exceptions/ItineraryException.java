package ufcg.software.engineering.trip.share.exceptions;

public class ItineraryException extends RuntimeException {
    public enum Reason {
        INVALID_PERIOD,
        PERIOD_OUTSIDE_TRIP,
        DAYS_OUTSIDE_PERIOD,
        CONFIRMATION_REQUIRED,
        ITINERARY_NOT_FOUND,
        PLACE_NOT_FOUND
    }

    private final Reason reason;

    public ItineraryException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}

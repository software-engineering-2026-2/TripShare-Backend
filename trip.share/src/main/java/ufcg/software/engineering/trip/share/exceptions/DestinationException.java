package ufcg.software.engineering.trip.share.exceptions;

public class DestinationException extends RuntimeException {
    public enum Reason { INVALID_SEARCH, INVALID_REQUEST, DESTINATION_NOT_FOUND }

    private final Reason reason;

    public DestinationException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}

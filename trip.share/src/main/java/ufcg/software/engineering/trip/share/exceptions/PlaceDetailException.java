package ufcg.software.engineering.trip.share.exceptions;

public class PlaceDetailException extends RuntimeException {
    public enum Reason { INVALID_PLACE_ID, INVALID_SOURCE, INVALID_EXTERNAL_ID, PLACE_NOT_FOUND }

    private final Reason reason;

    public PlaceDetailException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}

package ufcg.software.engineering.trip.share.exceptions;

import java.util.List;
import ufcg.software.engineering.trip.share.dto.DailyItineraryResponse.Warning;

public class DailyItineraryException extends RuntimeException {
    public enum Reason {
        INVALID_REQUEST, RESOURCE_NOT_FOUND, STALE_REVISION, WARNINGS
    }

    private final Reason reason;
    private final Long revision;
    private final String confirmation;
    private final List<Warning> warnings;

    public DailyItineraryException(Reason reason, String message) {
        this(reason, message, null, null, List.of());
    }

    public DailyItineraryException(Reason reason, String message, Long revision,
                                   String confirmation, List<Warning> warnings) {
        super(message);
        this.reason = reason;
        this.revision = revision;
        this.confirmation = confirmation;
        this.warnings = warnings;
    }

    public Reason reason() {
        return reason;
    }

    public Long revision() {
        return revision;
    }

    public String confirmation() {
        return confirmation;
    }

    public List<Warning> warnings() {
        return warnings;
    }
}

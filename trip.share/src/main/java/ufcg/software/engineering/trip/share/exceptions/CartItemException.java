package ufcg.software.engineering.trip.share.exceptions;

import java.util.List;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionConflictResponse.Warning;

public class CartItemException extends RuntimeException {
    public enum Reason {
        INVALID_REQUEST, RESOURCE_NOT_FOUND, WARNINGS
    }

    private final Reason reason;
    private final long revision;
    private final String confirmation;
    private final List<Warning> warnings;

    public CartItemException(Reason reason, String message) {
        this(reason, message, 0, null, List.of());
    }

    public CartItemException(long revision, String confirmation, List<Warning> warnings) {
        this(Reason.WARNINGS, "Cart item warnings require confirmation", revision, confirmation, warnings);
    }

    private CartItemException(Reason reason, String message, long revision, String confirmation,
                              List<Warning> warnings) {
        super(message);
        this.reason = reason;
        this.revision = revision;
        this.confirmation = confirmation;
        this.warnings = warnings;
    }

    public Reason reason() {
        return reason;
    }

    public long revision() {
        return revision;
    }

    public String confirmation() {
        return confirmation;
    }

    public List<Warning> warnings() {
        return warnings;
    }
}

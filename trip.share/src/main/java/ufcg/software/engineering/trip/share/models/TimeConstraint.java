package ufcg.software.engineering.trip.share.models;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.LocalTime;
import java.util.Objects;
import org.hibernate.annotations.ColumnDefault;

/**
 * Time restriction of a cart item or activity (RF-10). The database also checks that a window
 * is at least as long as the item duration, which this value does not know.
 */
@Embeddable
public record TimeConstraint(
        @Enumerated(EnumType.STRING)
        @ColumnDefault("'FREE'")
        @Column(name = "time_constraint", nullable = false, columnDefinition = "text")
        TimeConstraintType type,

        @Column(name = "constraint_start")
        LocalTime start,

        @Column(name = "constraint_end")
        LocalTime end) {

    public TimeConstraint {
        Objects.requireNonNull(type);
        boolean valid = switch (type) {
            case FREE -> start == null && end == null;
            case FIXED_START -> start != null && end == null;
            case WINDOW -> start != null && end != null && end.isAfter(start);
        };
        if (!valid) {
            throw new IllegalArgumentException("Invalid times for time constraint " + type);
        }
    }

    public static TimeConstraint free() {
        return new TimeConstraint(TimeConstraintType.FREE, null, null);
    }
}

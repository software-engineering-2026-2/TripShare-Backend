package ufcg.software.engineering.trip.share.models;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;

/** A stop of a trip, with its own period inside the trip period. */
@Entity
@Table(name = "itineraries")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Itinerary {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false, foreignKey = @ForeignKey(name = "fk_itineraries_trip"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Trip trip;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "destination_id", foreignKey = @ForeignKey(name = "fk_itineraries_destination"))
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Destination destination;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static Itinerary create(Trip trip, String name, String description, Destination destination,
                                   LocalDate startDate, LocalDate endDate) {
        Itinerary itinerary = new Itinerary();
        itinerary.trip = Objects.requireNonNull(trip);
        itinerary.name = Objects.requireNonNull(name).trim();
        itinerary.description = normalizeDescription(description);
        itinerary.destination = destination;
        itinerary.startDate = Objects.requireNonNull(startDate);
        itinerary.endDate = Objects.requireNonNull(endDate);
        return itinerary;
    }

    /** Null arguments keep the current value; a blank description clears it. */
    public void update(String name, String description, Destination destination,
                       LocalDate startDate, LocalDate endDate) {
        if (name != null) {
            this.name = name.trim();
        }
        if (description != null) {
            this.description = normalizeDescription(description);
        }
        if (destination != null) {
            this.destination = destination;
        }
        this.startDate = Objects.requireNonNull(startDate);
        this.endDate = Objects.requireNonNull(endDate);
    }

    private static String normalizeDescription(String description) {
        return description == null || description.isBlank() ? null : description.trim();
    }
}

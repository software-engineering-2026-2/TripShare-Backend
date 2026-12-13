package ufcg.software.engineering.trip.share.models;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "trips")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Trip {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_trips_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    /** Optional fixed destination (RF-04); a destination in use cannot be deleted. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "destination_id", foreignKey = @ForeignKey(name = "fk_trips_destination"))
    private Destination destination;

    /** Optional trip interest preferences. */
    @ManyToMany
    @JoinTable(name = "trip_interests",
            joinColumns = @JoinColumn(name = "trip_id", foreignKey = @ForeignKey(name = "fk_trip_interests_trip")),
            inverseJoinColumns = @JoinColumn(name = "interest_code",
                    foreignKey = @ForeignKey(name = "fk_trip_interests_interest")))
    private Set<Interest> interests = new HashSet<>();

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 120)
    private String origin;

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

    @ColumnDefault("0")
    @Column(name = "itinerary_revision", nullable = false)
    private long itineraryRevision;

    public void advanceItineraryRevision() {
        itineraryRevision++;
    }

    @Version
    @Column(nullable = false)
    private Long version;

    public static Trip create(User user, String name, String origin, LocalDate startDate, LocalDate endDate) {
        Trip trip = new Trip();
        trip.user = Objects.requireNonNull(user);
        trip.name = Objects.requireNonNull(name).trim();
        trip.origin = normalizeOrigin(origin);
        trip.startDate = Objects.requireNonNull(startDate);
        trip.endDate = Objects.requireNonNull(endDate);
        return trip;
    }

    /** Null arguments keep the current value; a blank origin clears it. */
    public void update(String name, String origin, LocalDate startDate, LocalDate endDate) {
        if (name != null) {
            this.name = name.trim();
        }
        if (origin != null) {
            this.origin = normalizeOrigin(origin);
        }
        this.startDate = Objects.requireNonNull(startDate);
        this.endDate = Objects.requireNonNull(endDate);
    }

    public void changeDestination(Destination destination) {
        this.destination = Objects.requireNonNull(destination);
    }

    public int getDurationDays() {
        return Math.toIntExact(ChronoUnit.DAYS.between(startDate, endDate) + 1);
    }

    private static String normalizeOrigin(String origin) {
        return origin == null || origin.isBlank() ? null : origin.trim();
    }
}

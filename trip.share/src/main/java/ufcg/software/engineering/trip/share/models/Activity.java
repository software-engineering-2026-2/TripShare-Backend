package ufcg.software.engineering.trip.share.models;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

/** Something planned for a day. Times are local to the itinerary location. */
@Entity
@Table(name = "activities")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Activity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "itinerary_day_id", nullable = false, foreignKey = @ForeignKey(name = "fk_activities_day"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ItineraryDay itineraryDay;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "place_id", foreignKey = @ForeignKey(name = "fk_activities_place"))
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Place place;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    @JdbcTypeCode(SqlTypes.LOCAL_TIME)
    @Column(name = "starts_at", nullable = false)
    private LocalTime startsAt;

    /** The end time is derived: startsAt + durationMinutes. */
    @Column(name = "duration_minutes", nullable = false)
    private Short durationMinutes;

    @ColumnDefault("0")
    @Column(nullable = false)
    private int position;

    /** Estimated travel time before this activity; null when unknown. */
    @Column(name = "travel_minutes")
    private Short travelMinutes;

    @ColumnDefault("false")
    @Column(name = "estimate_pending", nullable = false)
    private boolean estimatePending;

    @Embedded
    private TimeConstraint timeConstraint = TimeConstraint.free();

    @Column(precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(precision = 9, scale = 6)
    private BigDecimal longitude;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static Activity create(ItineraryDay day, LocalTime startsAt, int position, Details details) {
        Activity activity = new Activity();
        activity.schedule(day, startsAt, position, details);
        return activity;
    }

    public void schedule(ItineraryDay day, LocalTime startsAt, int position, Details details) {
        this.itineraryDay = day;
        this.startsAt = startsAt;
        this.position = position;
        this.place = details.place();
        this.name = details.name();
        this.description = details.description();
        this.latitude = details.latitude();
        this.longitude = details.longitude();
        this.durationMinutes = details.durationMinutes();
        this.travelMinutes = details.travelMinutes();
        this.estimatePending = details.estimatePending();
        this.timeConstraint = details.timeConstraint();
    }

    public record Details(Place place, String name, String description, BigDecimal latitude, BigDecimal longitude,
                          Short durationMinutes, Short travelMinutes, boolean estimatePending,
                          TimeConstraint timeConstraint) {}
}

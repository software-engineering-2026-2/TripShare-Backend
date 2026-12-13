package ufcg.software.engineering.trip.share.models;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;

/** Unallocated trip item (RF-10, RF-11). Without a day it belongs to the global cart. */
@Entity
@Table(name = "cart_items")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CartItem {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false, foreignKey = @ForeignKey(name = "fk_cart_items_trip"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Trip trip;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "itinerary_day_id", foreignKey = @ForeignKey(name = "fk_cart_items_day"))
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private ItineraryDay itineraryDay;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "place_id", foreignKey = @ForeignKey(name = "fk_cart_items_place"))
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Place place;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "duration_minutes", nullable = false)
    private Short durationMinutes;

    @Column(precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "travel_minutes")
    private Short travelMinutes;

    @ColumnDefault("false")
    @Column(name = "estimate_pending", nullable = false)
    private boolean estimatePending;

    @Embedded
    private TimeConstraint timeConstraint = TimeConstraint.free();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static CartItem create(Trip trip, ItineraryDay day, Activity.Details details) {
        CartItem item = new CartItem();
        item.trip = trip;
        item.itineraryDay = day;
        item.place = details.place();
        item.name = details.name();
        item.description = details.description();
        item.latitude = details.latitude();
        item.longitude = details.longitude();
        item.durationMinutes = details.durationMinutes();
        item.travelMinutes = details.travelMinutes();
        item.estimatePending = details.estimatePending();
        item.timeConstraint = details.timeConstraint();
        return item;
    }

    public static CartItem unallocate(Trip trip, Activity activity) {
        return create(trip, null, new Activity.Details(activity.getPlace(), activity.getName(), activity.getDescription(),
                activity.getLatitude(), activity.getLongitude(), activity.getDurationMinutes(), activity.getTravelMinutes(),
                activity.isEstimatePending(), activity.getTimeConstraint()));
    }

    public void assignDay(ItineraryDay day) {
        this.itineraryDay = day;
    }

    public void updateDuration(short durationMinutes) {
        this.durationMinutes = durationMinutes;
    }

    public void updateTimeConstraint(TimeConstraint timeConstraint) {
        this.timeConstraint = timeConstraint;
    }
}

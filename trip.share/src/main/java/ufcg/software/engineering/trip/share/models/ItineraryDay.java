package ufcg.software.engineering.trip.share.models;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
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

@Entity
@Table(name = "itinerary_days", uniqueConstraints = @UniqueConstraint(
        name = "uq_itinerary_days_day", columnNames = {"trip_id", "day"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ItineraryDay {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_itinerary_days_trip"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Trip trip;

    @Column(nullable = false)
    private LocalDate day;

    private static final LocalTime DEFAULT_DEPARTURE = LocalTime.of(8, 0);
    private static final LocalTime DEFAULT_RETURN = LocalTime.of(20, 0);

    @ColumnDefault("'08:00:00'")
    @JdbcTypeCode(SqlTypes.LOCAL_TIME)
    @Column(name = "departure_time", nullable = false)
    private LocalTime departureTime = DEFAULT_DEPARTURE;

    @ColumnDefault("'20:00:00'")
    @JdbcTypeCode(SqlTypes.LOCAL_TIME)
    @Column(name = "return_time", nullable = false)
    private LocalTime returnTime = DEFAULT_RETURN;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static ItineraryDay create(Trip trip, LocalDate date) {
        ItineraryDay day = new ItineraryDay();
        day.trip = trip;
        day.day = date;
        return day;
    }

    public boolean hasCustomWindow() {
        return !DEFAULT_DEPARTURE.equals(departureTime) || !DEFAULT_RETURN.equals(returnTime);
    }

    public void changeWindow(LocalTime departureTime, LocalTime returnTime) {
        this.departureTime = departureTime;
        this.returnTime = returnTime;
    }
}

package ufcg.software.engineering.trip.share.models;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "itinerary_days", uniqueConstraints = @UniqueConstraint(
        name = "uq_itinerary_days_day", columnNames = {"itinerary_id", "day"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ItineraryDay {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "itinerary_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_itinerary_days_itinerary"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Itinerary itinerary;

    @Column(nullable = false)
    private LocalDate day;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

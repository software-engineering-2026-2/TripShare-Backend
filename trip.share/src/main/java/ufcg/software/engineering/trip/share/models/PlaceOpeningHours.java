package ufcg.software.engineering.trip.share.models;

import jakarta.persistence.*;
import java.time.LocalTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** Opening interval of a place. closesAt before opensAt means it closes after midnight. */
@Entity
@Table(name = "place_opening_hours", uniqueConstraints = @UniqueConstraint(
        name = "uq_place_opening_hours", columnNames = {"place_id", "weekday", "opens_at"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlaceOpeningHours {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "place_id", nullable = false, foreignKey = @ForeignKey(name = "fk_place_opening_hours_place"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Place place;

    /** ISO 8601 weekday, same as {@link java.time.DayOfWeek#getValue()} (1 = Monday). */
    @Column(nullable = false)
    private Short weekday;

    @Column(name = "opens_at", nullable = false)
    private LocalTime opensAt;

    @Column(name = "closes_at", nullable = false)
    private LocalTime closesAt;
}

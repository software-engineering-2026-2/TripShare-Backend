package ufcg.software.engineering.trip.share.models;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

/** Attraction or venue a traveler can visit. Cities are {@link Destination}s. */
@Entity
@Table(name = "places", uniqueConstraints = @UniqueConstraint(
        name = "uq_places_external", columnNames = {"source", "external_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Place {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Destination of the trip that imported this place; null when unknown. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "destination_id", foreignKey = @ForeignKey(name = "fk_places_destination"))
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Destination destination;

    @Column(nullable = false, columnDefinition = "text")
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    @Column(columnDefinition = "text")
    private String address;

    @Column(columnDefinition = "text")
    private String region;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country_code", length = 2)
    private String countryCode;

    @Column(precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(nullable = false, columnDefinition = "text")
    private String source;

    @Column(name = "external_id", columnDefinition = "text")
    private String externalId;

    @Column(name = "source_url", columnDefinition = "text")
    private String sourceUrl;

    /** Category label from the source; null means not informed. */
    @Column(columnDefinition = "text")
    private String category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "interest_code", foreignKey = @ForeignKey(name = "fk_places_interest"))
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Interest interest;

    @Column(columnDefinition = "text")
    private String neighborhood;

    @Column(name = "photo_url", columnDefinition = "text")
    private String photoUrl;

    @Column(name = "estimated_duration_minutes")
    private Short estimatedDurationMinutes;

    /** Source price scale from 1 (cheap) to 4 (expensive). */
    @Column(name = "price_level")
    private Short priceLevel;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static Place create(String name, String source) {
        Place place = new Place();
        place.name = Objects.requireNonNull(name);
        place.source = Objects.requireNonNull(source);
        return place;
    }
}

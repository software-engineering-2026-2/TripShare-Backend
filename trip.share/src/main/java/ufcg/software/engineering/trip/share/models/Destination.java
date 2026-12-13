package ufcg.software.engineering.trip.share.models;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

/**
 * Where a trip or stop happens, usually a city (RF-04). Attractions to visit are {@link Place}s.
 * It comes from the provider or is typed by a user, who is then the only one to find it in searches.
 */
@Entity
@Table(name = "destinations", uniqueConstraints = @UniqueConstraint(
        name = "uq_destinations_external", columnNames = {"source", "external_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Destination {
    public static final String MANUAL_SOURCE = "MANUAL";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, columnDefinition = "text")
    private String source;

    /** Provider ID; null only for manual destinations. */
    @Column(name = "external_id", columnDefinition = "text")
    private String externalId;

    @Column(nullable = false, columnDefinition = "text")
    private String name;

    /** Tells apart destinations with the same name in one region; null when unknown. */
    @Column(columnDefinition = "text")
    private String municipality;

    @Column(columnDefinition = "text")
    private String region;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    /** Author of a manual destination; null for provider destinations or when the author was deleted. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by", foreignKey = @ForeignKey(name = "fk_destinations_created_by"))
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private User createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static Destination create(String source, String externalId, String name, String municipality,
                                     String region, String countryCode, BigDecimal latitude, BigDecimal longitude) {
        Destination destination = withDetails(name, municipality, region, countryCode, latitude, longitude);
        destination.source = Objects.requireNonNull(source);
        destination.externalId = Objects.requireNonNull(externalId);
        return destination;
    }

    public static Destination createManual(User author, String name, String municipality, String region,
                                           String countryCode, BigDecimal latitude, BigDecimal longitude) {
        Destination destination = withDetails(name, municipality, region, countryCode, latitude, longitude);
        destination.source = MANUAL_SOURCE;
        destination.createdBy = Objects.requireNonNull(author);
        return destination;
    }

    private static Destination withDetails(String name, String municipality, String region, String countryCode,
                                           BigDecimal latitude, BigDecimal longitude) {
        Destination destination = new Destination();
        destination.name = Objects.requireNonNull(name);
        destination.municipality = municipality;
        destination.region = region;
        destination.countryCode = Objects.requireNonNull(countryCode);
        destination.latitude = latitude.setScale(6, RoundingMode.HALF_UP);
        destination.longitude = longitude.setScale(6, RoundingMode.HALF_UP);
        return destination;
    }
}

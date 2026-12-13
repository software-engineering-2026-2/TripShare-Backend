package ufcg.software.engineering.trip.share.models;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

/** Where a trip or stop happens, usually a city (RF-04). Attractions to visit are {@link Place}s. */
@Entity
@Table(name = "destinations", uniqueConstraints = @UniqueConstraint(
        name = "uq_destinations_external", columnNames = {"source", "external_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Destination {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, columnDefinition = "text")
    private String source;

    @Column(name = "external_id", nullable = false, columnDefinition = "text")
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

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static Destination create(String source, String externalId, String name, String municipality,
                                     String region, String countryCode, BigDecimal latitude, BigDecimal longitude) {
        Destination destination = new Destination();
        destination.source = Objects.requireNonNull(source);
        destination.externalId = Objects.requireNonNull(externalId);
        destination.name = Objects.requireNonNull(name);
        destination.municipality = municipality;
        destination.region = region;
        destination.countryCode = Objects.requireNonNull(countryCode);
        destination.latitude = Objects.requireNonNull(latitude);
        destination.longitude = Objects.requireNonNull(longitude);
        return destination;
    }
}

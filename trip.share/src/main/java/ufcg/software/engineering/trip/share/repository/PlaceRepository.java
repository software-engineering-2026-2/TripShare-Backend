package ufcg.software.engineering.trip.share.repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ufcg.software.engineering.trip.share.models.Place;

public interface PlaceRepository extends JpaRepository<Place, UUID> {
    Optional<Place> findBySourceAndExternalId(String source, String externalId);

    @Modifying
    @Query(value = """
            INSERT INTO places (source, external_id, name, description, address, region, country_code,
                                latitude, longitude, source_url, category, neighborhood, photo_url, price_level,
                                destination_id)
            VALUES (:source, :externalId, :name, :description, :address, :region, :countryCode,
                    :latitude, :longitude, :sourceUrl, :category, :neighborhood, :photoUrl, :priceLevel,
                    :destinationId)
            ON CONFLICT ON CONSTRAINT uq_places_external DO NOTHING
            """, nativeQuery = true)
    void insertExternalPlace(String source, String externalId, String name, String description, String address,
                             String region, String countryCode, BigDecimal latitude, BigDecimal longitude,
                             String sourceUrl, String category, String neighborhood, String photoUrl, Short priceLevel,
                             UUID destinationId);

    List<Place> findBySourceAndExternalIdIn(String source, Collection<String> externalIds);

    @Query("""
            SELECT p.externalId FROM Place p
            WHERE p.source = :source AND p.externalId IN :externalIds
              AND (EXISTS (SELECT c.id FROM CartItem c WHERE c.trip.id = :tripId AND c.place = p)
                OR EXISTS (SELECT a.id FROM Activity a WHERE a.itineraryDay.trip.id = :tripId AND a.place = p))
            """)
    List<String> findAddedExternalIdsByTrip(UUID tripId, String source, Collection<String> externalIds);

    /** Distinct catalog places referenced by the trip's activities. */
    @Query("""
            SELECT p FROM Place p
            WHERE p.id IN (SELECT a.place.id FROM Activity a WHERE a.itineraryDay.trip.id = :tripId)
            ORDER BY p.name, p.id
            """)
    Page<Place> findUsedByTrip(UUID tripId, Pageable pageable);
}

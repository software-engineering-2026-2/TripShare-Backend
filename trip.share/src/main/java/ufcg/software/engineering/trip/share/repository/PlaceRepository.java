package ufcg.software.engineering.trip.share.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ufcg.software.engineering.trip.share.models.Place;

public interface PlaceRepository extends JpaRepository<Place, UUID> {
    List<Place> findBySourceAndExternalIdIn(String source, Collection<String> externalIds);

    @Query("""
            SELECT p.externalId FROM Place p
            WHERE p.source = :source AND p.externalId IN :externalIds
              AND (EXISTS (SELECT c.id FROM CartItem c WHERE c.trip.id = :tripId AND c.place = p)
                OR EXISTS (SELECT a.id FROM Activity a WHERE a.itineraryDay.trip.id = :tripId AND a.place = p))
            """)
    List<String> findAddedExternalIdsByTrip(UUID tripId, String source, Collection<String> externalIds);

    /** Distinct catalog places referenced by the trip's itineraries or activities. */
    @Query("""
            SELECT p FROM Place p
            WHERE p.id IN (SELECT i.place.id FROM Itinerary i WHERE i.trip.id = :tripId)
               OR p.id IN (SELECT a.place.id FROM Activity a WHERE a.itineraryDay.trip.id = :tripId)
            ORDER BY p.name, p.id
            """)
    Page<Place> findUsedByTrip(UUID tripId, Pageable pageable);
}

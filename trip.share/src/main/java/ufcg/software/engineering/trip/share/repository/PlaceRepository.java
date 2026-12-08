package ufcg.software.engineering.trip.share.repository;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ufcg.software.engineering.trip.share.models.Place;

public interface PlaceRepository extends JpaRepository<Place, UUID> {
    /** Distinct catalog places referenced by the trip's itineraries or activities. */
    @Query("""
            SELECT p FROM Place p
            WHERE p.id IN (SELECT i.place.id FROM Itinerary i WHERE i.trip.id = :tripId)
               OR p.id IN (SELECT a.place.id FROM Activity a WHERE a.itineraryDay.itinerary.trip.id = :tripId)
            ORDER BY p.name, p.id
            """)
    Page<Place> findUsedByTrip(UUID tripId, Pageable pageable);
}

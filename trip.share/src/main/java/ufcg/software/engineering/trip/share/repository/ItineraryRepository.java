package ufcg.software.engineering.trip.share.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ufcg.software.engineering.trip.share.models.Itinerary;

public interface ItineraryRepository extends JpaRepository<Itinerary, UUID> {
    Optional<Itinerary> findByIdAndTripId(UUID id, UUID tripId);

    long countByTripId(UUID tripId);

    List<Itinerary> findByTripIdOrderByStartDateAscNameAscIdAsc(UUID tripId, Pageable pageable);

    @Query("SELECT i FROM Itinerary i JOIN FETCH i.destination WHERE i.trip.id = :tripId")
    List<Itinerary> findWithDestinationsByTripId(UUID tripId);
}

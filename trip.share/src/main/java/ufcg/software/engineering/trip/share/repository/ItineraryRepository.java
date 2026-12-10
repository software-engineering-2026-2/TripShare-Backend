package ufcg.software.engineering.trip.share.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import ufcg.software.engineering.trip.share.models.Itinerary;

public interface ItineraryRepository extends JpaRepository<Itinerary, UUID> {
    Optional<Itinerary> findByIdAndTripId(UUID id, UUID tripId);

    long countByTripId(UUID tripId);

    List<Itinerary> findByTripIdOrderByStartDateAscNameAscIdAsc(UUID tripId, Pageable pageable);
}

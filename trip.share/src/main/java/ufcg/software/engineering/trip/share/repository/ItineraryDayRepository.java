package ufcg.software.engineering.trip.share.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ufcg.software.engineering.trip.share.models.ItineraryDay;

public interface ItineraryDayRepository extends JpaRepository<ItineraryDay, UUID> {
    List<ItineraryDay> findByTripIdOrderByDayAsc(UUID tripId);

    Optional<ItineraryDay> findByTripIdAndId(UUID tripId, UUID id);
}

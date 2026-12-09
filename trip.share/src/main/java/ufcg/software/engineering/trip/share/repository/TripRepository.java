package ufcg.software.engineering.trip.share.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ufcg.software.engineering.trip.share.dto.ItineraryConflict;
import ufcg.software.engineering.trip.share.dto.TripDeletePreview.ItineraryImpact;
import ufcg.software.engineering.trip.share.models.Trip;

public interface TripRepository extends JpaRepository<Trip, UUID> {
    Page<Trip> findByUserId(UUID userId, Pageable pageable);

    long countByUserId(UUID userId);

    @Query("SELECT count(i) FROM Itinerary i WHERE i.trip.id = :tripId")
    long countItineraries(UUID tripId);

    @Query("""
            SELECT new ufcg.software.engineering.trip.share.dto.TripDeletePreview$ItineraryImpact(
                       i.id, i.name, i.startDate, i.endDate,
                       (SELECT count(d) FROM ItineraryDay d WHERE d.itinerary = i),
                       (SELECT count(a) FROM Activity a WHERE a.itineraryDay.itinerary = i))
            FROM Itinerary i
            WHERE i.trip.id = :tripId
            ORDER BY i.startDate, i.name, i.id
            """)
    List<ItineraryImpact> findDeletionImpact(UUID tripId, Pageable pageable);

    @Query("""
            SELECT new ufcg.software.engineering.trip.share.dto.ItineraryConflict(i.id, i.name, i.startDate, i.endDate)
            FROM Itinerary i
            WHERE i.trip.id = :tripId AND (i.startDate < :startDate OR i.endDate > :endDate)
            ORDER BY i.startDate, i.name, i.id
            """)
    List<ItineraryConflict> findItinerariesOutsidePeriod(UUID tripId, LocalDate startDate, LocalDate endDate);
}

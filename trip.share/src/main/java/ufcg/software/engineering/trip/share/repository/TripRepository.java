package ufcg.software.engineering.trip.share.repository;

import java.time.LocalDate;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import ufcg.software.engineering.trip.share.dto.ItineraryConflict;
import ufcg.software.engineering.trip.share.dto.TripDeletePreview.ItineraryImpact;
import ufcg.software.engineering.trip.share.models.Trip;

public interface TripRepository extends JpaRepository<Trip, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Trip t WHERE t.id = :id")
    Optional<Trip> findForUpdate(UUID id);

    @Query("""
            SELECT d.day FROM ItineraryDay d
            WHERE d.trip.id = :tripId AND (d.day < :startDate OR d.day > :endDate)
              AND (d.departureTime <> :departure OR d.returnTime <> :returnTime
                   OR EXISTS (SELECT a FROM Activity a WHERE a.itineraryDay = d)
                   OR EXISTS (SELECT c FROM CartItem c WHERE c.itineraryDay = d))
            ORDER BY d.day
            """)
    List<LocalDate> findPlannedDatesOutsidePeriod(UUID tripId, LocalDate startDate, LocalDate endDate,
                                                  java.time.LocalTime departure, java.time.LocalTime returnTime);

    @Query("SELECT count(d) FROM ItineraryDay d WHERE d.trip.id = :tripId")
    long countDays(UUID tripId);

    @Query("SELECT count(a) FROM Activity a WHERE a.itineraryDay.trip.id = :tripId")
    long countActivities(UUID tripId);

    @Query("SELECT count(c) FROM CartItem c WHERE c.trip.id = :tripId")
    long countCartItems(UUID tripId);

    /** Loads the destinations together, since every listed trip shows its own. */
    @EntityGraph(attributePaths = "destination")
    Page<Trip> findByUserId(UUID userId, Pageable pageable);

    long countByUserId(UUID userId);

    @Query("SELECT count(i) FROM Itinerary i WHERE i.trip.id = :tripId")
    long countItineraries(UUID tripId);

    @Query("""
            SELECT new ufcg.software.engineering.trip.share.dto.TripDeletePreview$ItineraryImpact(
                       i.id, i.name, i.startDate, i.endDate,
                       (SELECT count(d) FROM ItineraryDay d WHERE d.trip = i.trip AND d.day BETWEEN i.startDate AND i.endDate),
                       (SELECT count(a) FROM Activity a WHERE a.itineraryDay.trip = i.trip
                           AND a.itineraryDay.day BETWEEN i.startDate AND i.endDate))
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

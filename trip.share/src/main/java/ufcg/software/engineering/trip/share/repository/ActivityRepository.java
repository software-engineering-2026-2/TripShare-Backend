package ufcg.software.engineering.trip.share.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ufcg.software.engineering.trip.share.models.Activity;

public interface ActivityRepository extends JpaRepository<Activity, UUID> {
    List<Activity> findByItineraryDayIdIn(Collection<UUID> dayIds);

    @Query("""
            SELECT a.id FROM Activity a WHERE a.itineraryDay.trip.id = :tripId AND a.place.id = :placeId
            ORDER BY a.id
            """)
    List<UUID> findIdsByTripIdAndPlaceId(UUID tripId, UUID placeId);

    @Query("""
            SELECT a.itineraryDay.id AS dayId, count(a) AS total
            FROM Activity a WHERE a.itineraryDay.trip.id = :tripId GROUP BY a.itineraryDay.id
            """)
    List<DayCount> countByDay(UUID tripId);

    interface DayCount {
        UUID getDayId();

        long getTotal();
    }
}

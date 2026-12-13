package ufcg.software.engineering.trip.share.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ufcg.software.engineering.trip.share.models.PlaceOpeningHours;

public interface PlaceOpeningHoursRepository extends JpaRepository<PlaceOpeningHours, UUID> {
    List<PlaceOpeningHours> findByPlaceIdOrderByWeekdayAscOpensAtAsc(UUID placeId);
}

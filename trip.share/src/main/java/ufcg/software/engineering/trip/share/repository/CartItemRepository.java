package ufcg.software.engineering.trip.share.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ufcg.software.engineering.trip.share.models.CartItem;

public interface CartItemRepository extends JpaRepository<CartItem, UUID> {
    Optional<CartItem> findByTripIdAndId(UUID tripId, UUID id);

    long countByTripId(UUID tripId);

    @Query("SELECT c.id FROM CartItem c WHERE c.trip.id = :tripId AND c.place.id = :placeId ORDER BY c.id")
    List<UUID> findIdsByTripIdAndPlaceId(UUID tripId, UUID placeId);

    @Query("SELECT c FROM CartItem c LEFT JOIN FETCH c.itineraryDay LEFT JOIN FETCH c.place WHERE c.trip.id = :tripId ORDER BY c.createdAt ASC, c.id ASC")
    List<CartItem> findByTripIdWithDayAndPlaceOrderByCreatedAtAscIdAsc(UUID tripId);
}

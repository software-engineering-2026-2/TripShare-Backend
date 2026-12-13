package ufcg.software.engineering.trip.share.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import ufcg.software.engineering.trip.share.dto.CartItemAdditionResponse.CartEntry;

public record TripCartResponse(long unallocatedCount, List<CartEntry> global, List<DayCart> days) {
    public record DayCart(UUID dayId, LocalDate date, List<CartEntry> items) {}
}

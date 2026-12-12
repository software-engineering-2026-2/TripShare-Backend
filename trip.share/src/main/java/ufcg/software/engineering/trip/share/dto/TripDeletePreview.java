package ufcg.software.engineering.trip.share.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TripDeletePreview(List<ItineraryImpact> content, int page, int size,
                                long totalElements, long totalPages, boolean last,
                                long dayCount, long activityCount, long cartItemCount) {
    public record ItineraryImpact(UUID id, String name, LocalDate startDate, LocalDate endDate,
                                  long dayCount, long activityCount) {}
}

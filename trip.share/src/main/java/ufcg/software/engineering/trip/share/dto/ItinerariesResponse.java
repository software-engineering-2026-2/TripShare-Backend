package ufcg.software.engineering.trip.share.dto;

import java.util.List;

public record ItinerariesResponse(
        List<ItineraryResponse> content,
        int page,
        int size,
        long totalElements,
        long totalPages,
        boolean last) {
}

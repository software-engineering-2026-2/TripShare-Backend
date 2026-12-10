package ufcg.software.engineering.trip.share.dto;

import java.util.List;
import org.springframework.data.domain.Page;

public record TripsResponse(
        List<TripResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last) {

    public static TripsResponse from(Page<TripResponse> trips) {
        return new TripsResponse(
                trips.getContent(),
                trips.getNumber(),
                trips.getSize(),
                trips.getTotalElements(),
                trips.getTotalPages(),
                (long) trips.getNumber() + 1 >= trips.getTotalPages());
    }
}

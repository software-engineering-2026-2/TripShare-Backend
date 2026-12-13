package ufcg.software.engineering.trip.share.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import ufcg.software.engineering.trip.share.models.Trip;

public record TripResponse(
        UUID id,
        UUID userId,
        String name,
        String origin,
        LocalDate startDate,
        LocalDate endDate,
        int durationDays,
        DestinationResponse destination,
        Instant createdAt,
        Instant updatedAt) {

    public static TripResponse from(Trip trip) {
        return new TripResponse(
                trip.getId(),
                trip.getUser().getId(),
                trip.getName(),
                trip.getOrigin(),
                trip.getStartDate(),
                trip.getEndDate(),
                trip.getDurationDays(),
                DestinationResponse.from(trip.getDestination()),
                trip.getCreatedAt(),
                trip.getUpdatedAt());
    }
}

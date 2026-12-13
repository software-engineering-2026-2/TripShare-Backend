package ufcg.software.engineering.trip.share.dto;

import java.time.LocalDate;
import java.util.UUID;
import ufcg.software.engineering.trip.share.models.Itinerary;

public record ItineraryResponse(
        UUID id,
        UUID tripId,
        String name,
        String description,
        UUID destinationId,
        LocalDate startDate,
        LocalDate endDate) {

    public static ItineraryResponse from(Itinerary itinerary) {
        return new ItineraryResponse(
                itinerary.getId(),
                itinerary.getTrip().getId(),
                itinerary.getName(),
                itinerary.getDescription(),
                itinerary.getDestination() == null ? null : itinerary.getDestination().getId(),
                itinerary.getStartDate(),
                itinerary.getEndDate());
    }
}

package ufcg.software.engineering.trip.share.dto;

import java.time.LocalDate;
import java.util.UUID;
import ufcg.software.engineering.trip.share.models.Itinerary;

public record ItineraryResponse(
        UUID id,
        UUID tripId,
        String name,
        String description,
        UUID placeId,
        LocalDate startDate,
        LocalDate endDate) {

    public static ItineraryResponse from(Itinerary itinerary) {
        return new ItineraryResponse(
                itinerary.getId(),
                itinerary.getTrip().getId(),
                itinerary.getName(),
                itinerary.getDescription(),
                itinerary.getPlace() == null ? null : itinerary.getPlace().getId(),
                itinerary.getStartDate(),
                itinerary.getEndDate());
    }
}

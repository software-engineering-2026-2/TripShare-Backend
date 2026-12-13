package ufcg.software.engineering.trip.share.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record UpdateItineraryRequest(
        @Size(max = 120) @Pattern(regexp = "(?s).*\\S.*") String name,
        String description,
        UUID destinationId,
        LocalDate startDate,
        LocalDate endDate) {
}

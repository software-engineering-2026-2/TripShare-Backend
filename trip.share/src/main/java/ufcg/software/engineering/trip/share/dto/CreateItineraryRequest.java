package ufcg.software.engineering.trip.share.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record CreateItineraryRequest(
        @NotBlank @Size(max = 120) String name,
        String description,
        UUID destinationId,
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate) {
}

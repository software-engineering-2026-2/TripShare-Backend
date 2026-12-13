package ufcg.software.engineering.trip.share.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record UpdateTripRequest(
        @Size(max = 120) @Pattern(regexp = ".*\\S.*") String name,
        @Size(max = 120) String origin,
        LocalDate startDate,
        LocalDate endDate,
        UUID destinationId
) {}

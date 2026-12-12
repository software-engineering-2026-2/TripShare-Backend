package ufcg.software.engineering.trip.share.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record SaveDailyItineraryRequest(
        @NotNull @PositiveOrZero Long revision,
        @NotEmpty List<@NotNull @Valid Day> days,
        List<@NotNull UUID> returnToCartActivityIds,
        String confirmation
) {
    public record Day(
            @NotNull UUID dayId,
            @NotNull LocalTime departureTime,
            @NotNull LocalTime returnTime,
            @NotNull List<@NotNull @Valid Entry> activities
    ) {}

    public record Entry(
            UUID activityId,
            UUID placeId,
            UUID cartItemId,
            @Size(max = 160) String name,
            String description,
            @Digits(integer = 3, fraction = 6) BigDecimal latitude,
            @Digits(integer = 3, fraction = 6) BigDecimal longitude,
            @NotNull LocalTime startsAt,
            @Min(1) @Max(1440) Short durationMinutes,
            @NotNull @PositiveOrZero Integer position
    ) {}
}

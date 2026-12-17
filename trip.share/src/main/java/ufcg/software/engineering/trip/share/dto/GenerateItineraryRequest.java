package ufcg.software.engineering.trip.share.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalTime;
import tools.jackson.databind.annotation.JsonDeserialize;

public record GenerateItineraryRequest(
        @NotNull @PositiveOrZero Long revision,
        @JsonDeserialize(using = AddCartItemRequest.StartTimeDeserializer.class) LocalTime departureTime,
        @JsonDeserialize(using = AddCartItemRequest.StartTimeDeserializer.class) LocalTime returnTime,
        Boolean confirmReplacement) {}

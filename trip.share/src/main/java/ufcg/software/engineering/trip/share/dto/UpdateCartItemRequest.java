package ufcg.software.engineering.trip.share.dto;

import java.util.UUID;
import tools.jackson.databind.annotation.JsonDeserialize;

public record UpdateCartItemRequest(
        UUID dayId,
        @JsonDeserialize(using = AddCartItemRequest.DurationDeserializer.class) Integer durationMinutes) {}

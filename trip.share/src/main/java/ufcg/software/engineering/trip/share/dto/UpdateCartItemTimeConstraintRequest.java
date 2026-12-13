package ufcg.software.engineering.trip.share.dto;

import java.time.LocalTime;
import tools.jackson.databind.annotation.JsonDeserialize;
import ufcg.software.engineering.trip.share.models.TimeConstraintType;

public record UpdateCartItemTimeConstraintRequest(
        TimeConstraintType type,
        @JsonDeserialize(using = AddCartItemRequest.StartTimeDeserializer.class) LocalTime start,
        @JsonDeserialize(using = AddCartItemRequest.StartTimeDeserializer.class) LocalTime end) {}

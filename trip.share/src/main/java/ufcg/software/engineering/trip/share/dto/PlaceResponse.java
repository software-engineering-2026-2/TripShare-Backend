package ufcg.software.engineering.trip.share.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record PlaceResponse(
        UUID id,
        String name,
        String description,
        String address,
        String region,
        String countryCode,
        BigDecimal latitude,
        BigDecimal longitude) {
}

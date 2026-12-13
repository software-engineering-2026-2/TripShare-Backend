package ufcg.software.engineering.trip.share.dto;

import java.util.UUID;
import ufcg.software.engineering.trip.share.models.Destination;

public record DestinationResponse(UUID id, String name, String municipality, String region, String countryCode) {
    public static DestinationResponse from(Destination destination) {
        return destination == null ? null : new DestinationResponse(destination.getId(), destination.getName(),
                destination.getMunicipality(), destination.getRegion(), destination.getCountryCode());
    }
}

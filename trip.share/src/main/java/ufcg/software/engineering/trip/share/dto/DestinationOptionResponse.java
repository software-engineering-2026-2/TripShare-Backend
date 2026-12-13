package ufcg.software.engineering.trip.share.dto;

import java.math.BigDecimal;
import java.util.UUID;
import ufcg.software.engineering.trip.share.models.Destination;

/** Search option; a null id means the destination is not saved yet. */
public record DestinationOptionResponse(UUID id, String source, String externalId, String name, String municipality,
                                        String region, String country, String countryCode, BigDecimal latitude,
                                        BigDecimal longitude) {
    public static DestinationOptionResponse from(Destination saved, String country) {
        return new DestinationOptionResponse(saved.getId(), saved.getSource(), saved.getExternalId(), saved.getName(),
                saved.getMunicipality(), saved.getRegion(), country, saved.getCountryCode(), saved.getLatitude(),
                saved.getLongitude());
    }

    public static DestinationOptionResponse from(ExternalDestinationData found, UUID savedId, String country) {
        return new DestinationOptionResponse(savedId, ExternalDestinationData.SOURCE, found.externalId(), found.name(),
                found.municipality(), found.region(), country, found.countryCode(), found.latitude(),
                found.longitude());
    }
}

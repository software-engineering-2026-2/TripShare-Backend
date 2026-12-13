package ufcg.software.engineering.trip.share.dto;

import java.math.BigDecimal;

/**
 * With an externalId, the provider supplies the data and only source matters; without it, the destination is manual.
 * The service validates the fields, because the profile must be checked first.
 */
public record CreateDestinationRequest(String source, String externalId, String name, String municipality,
                                       String region, String countryCode, BigDecimal latitude, BigDecimal longitude) {
}

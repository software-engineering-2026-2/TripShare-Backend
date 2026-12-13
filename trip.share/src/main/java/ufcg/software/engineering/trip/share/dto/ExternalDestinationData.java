package ufcg.software.engineering.trip.share.dto;

import java.math.BigDecimal;

/** Destination accepted from the provider; municipality and region may be null. */
public record ExternalDestinationData(String externalId, String name, String municipality, String region,
                                      String countryCode, BigDecimal latitude, BigDecimal longitude) {
    public static final String SOURCE = "GEONAMES";
}

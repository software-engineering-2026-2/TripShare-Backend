package ufcg.software.engineering.trip.share.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.planning")
public record PlanningProperties(double averageSpeedKmh) {
    public PlanningProperties {
        if (!Double.isFinite(averageSpeedKmh) || averageSpeedKmh <= 0) {
            throw new IllegalArgumentException("Planning average speed must be finite and positive");
        }
    }
}

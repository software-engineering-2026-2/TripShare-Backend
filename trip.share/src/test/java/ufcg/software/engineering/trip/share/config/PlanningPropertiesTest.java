package ufcg.software.engineering.trip.share.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.SystemEnvironmentPropertySource;

class PlanningPropertiesTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PlanningConfig.class);

    @Test
    void bindsAverageSpeedInKilometersPerHour() {
        runner.withPropertyValues("app.planning.average-speed-kmh=18.5")
                .run(context -> assertThat(context.getBean(PlanningProperties.class).averageSpeedKmh())
                        .isEqualTo(18.5));
    }

    @Test
    void overridesAverageSpeedUsingDeploymentVariable() {
        runner.withInitializer(new ConfigDataApplicationContextInitializer())
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("planning-test-env",
                                Map.of("APP_PLANNING_AVERAGE_SPEED_KMH", "12.5"))))
                .run(context -> assertThat(context.getBean(PlanningProperties.class).averageSpeedKmh())
                        .isEqualTo(12.5));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "NaN", "Infinity"})
    void rejectsInvalidSpeedAtStartup(String value) {
        runner.withPropertyValues("app.planning.average-speed-kmh=" + value)
                .run(context -> assertThat(context).hasFailed());
    }
}

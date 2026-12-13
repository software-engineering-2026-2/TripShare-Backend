package ufcg.software.engineering.trip.share.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

class LegalPropertiesTest {
    private static final String TERMS_VARIABLE = "APP_LEGAL_TERMS_OF_USE_VERSION";
    private static final String PRIVACY_VARIABLE = "APP_LEGAL_PRIVACY_POLICY_VERSION";

    /** Loads application.properties without the variables of the machine running the tests. */
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(LegalConfig.class)
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withInitializer(context -> context.getEnvironment().getPropertySources()
                    .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME));

    private ApplicationContextRunner withEnvironment(Map<String, Object> variables) {
        return runner.withInitializer(context -> context.getEnvironment().getPropertySources()
                .addFirst(new SystemEnvironmentPropertySource("test-env", variables)));
    }

    @Test
    void bind_withoutEnvironmentVariables_shouldUseInitialVersions() {
        runner.run(context -> assertThat(context.getBean(LegalProperties.class))
                .isEqualTo(new LegalProperties("1.0", "1.0")));
    }

    @Test
    void bind_environmentVariables_shouldSetEachVersion() {
        withEnvironment(Map.of(TERMS_VARIABLE, "2.0", PRIVACY_VARIABLE, "x".repeat(20)))
                .run(context -> assertThat(context.getBean(LegalProperties.class))
                        .isEqualTo(new LegalProperties("2.0", "x".repeat(20))));
    }

    static Stream<Arguments> invalidVersions() {
        return Stream.of(TERMS_VARIABLE, PRIVACY_VARIABLE).flatMap(variable ->
                Stream.of("", "   ", "x".repeat(21), " 1.0", "1.0 ").map(value -> Arguments.of(variable, value)));
    }

    @ParameterizedTest
    @MethodSource("invalidVersions")
    void bind_invalidVersion_shouldFailStartup(String variable, String value) {
        withEnvironment(Map.of(variable, value)).run(context -> assertThat(context).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"app.legal.terms-of-use-version=1.0", "app.legal.privacy-policy-version=1.0"})
    void bind_otherPropertyAbsent_shouldFailStartup(String onlyProperty) {
        new ApplicationContextRunner().withUserConfiguration(LegalConfig.class).withPropertyValues(onlyProperty)
                .run(context -> assertThat(context).hasFailed());
    }
}

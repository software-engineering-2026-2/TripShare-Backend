package ufcg.software.engineering.trip.share.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Version of each legal document (RF-01). The size limit matches terms_acceptances.version. */
@Validated
@ConfigurationProperties(prefix = "app.legal")
public record LegalProperties(
        @NotBlank @Size(max = 20) @Pattern(regexp = NO_OUTER_SPACES) String termsOfUseVersion,
        @NotBlank @Size(max = 20) @Pattern(regexp = NO_OUTER_SPACES) String privacyPolicyVersion) {

    private static final String NO_OUTER_SPACES = "\\S(.*\\S)?";
}

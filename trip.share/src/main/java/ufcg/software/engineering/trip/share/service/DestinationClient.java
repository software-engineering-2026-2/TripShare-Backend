package ufcg.software.engineering.trip.share.service;

import static ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException.Reason.SOURCE_UNAVAILABLE;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import ufcg.software.engineering.trip.share.dto.ExternalDestinationData;
import ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException;

/** Open-Meteo Geocoding client (GeoNames data). Non-commercial use only; the frontend shows the attribution. */
@Service
public class DestinationClient {
    private static final String BASE_URL = "https://geocoding-api.open-meteo.com/v1";
    private static final int RESULT_LIMIT = 10;
    /** Islands, states and municipalities; towns (PPL*) and countries (PCL*) are matched by prefix. */
    private static final Set<String> ACCEPTED_TYPES = Set.of("ISL", "ISLS", "ADM1", "ADM2");
    private static final String NEIGHBORHOOD_TYPE = "PPLX";

    private final String baseUrl;
    private final Duration timeout;
    private final HttpClient client;
    private final JsonMapper jsonMapper;

    @Autowired
    public DestinationClient(@Value("${app.destinations.timeout-seconds:5}") long timeoutSeconds, JsonMapper jsonMapper) {
        this(BASE_URL, Duration.ofSeconds(Math.max(1, timeoutSeconds)), jsonMapper);
    }

    DestinationClient(String baseUrl, Duration timeout, JsonMapper jsonMapper) {
        this.baseUrl = baseUrl;
        this.timeout = timeout;
        this.client = HttpClient.newBuilder().connectTimeout(timeout).build();
        this.jsonMapper = jsonMapper;
    }

    /** Accepted destinations in provider order; a null country searches everywhere. */
    public List<ExternalDestinationData> search(String name, String country) {
        String url = "/search?name=" + URLEncoder.encode(name, StandardCharsets.UTF_8) + "&count=" + RESULT_LIMIT
                + "&language=pt&format=json" + (country == null ? "" : "&countryCode=" + country);
        HttpResponse<String> response = get(url);
        if (response.statusCode() != 200) {
            throw new ExternalPlaceException(SOURCE_UNAVAILABLE);
        }
        List<Location> results = parse(response, SearchResponse.class).results();
        return results == null ? List.of() : results.stream().filter(Objects::nonNull).filter(Location::isAccepted)
                .map(Location::toData).toList();
    }

    /** Empty when the ID does not exist or is not an accepted destination. */
    public Optional<ExternalDestinationData> findById(String externalId) {
        HttpResponse<String> response = get("/get?id=" + externalId + "&language=pt&format=json");
        // The provider answers 400, not 404, for an unknown ID.
        if (response.statusCode() == 400) {
            return Optional.empty();
        }
        if (response.statusCode() != 200) {
            throw new ExternalPlaceException(SOURCE_UNAVAILABLE);
        }
        return Optional.of(parse(response, Location.class)).filter(Location::isAccepted).map(Location::toData);
    }

    private HttpResponse<String> get(String path) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path)).header("Accept", "application/json")
                .GET().build();
        CompletableFuture<HttpResponse<String>> call = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        try {
            // HttpRequest.timeout may stop at the headers; this limit also covers the body.
            return call.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            call.cancel(true);
            Thread.currentThread().interrupt();
            throw new ExternalPlaceException(SOURCE_UNAVAILABLE, exception);
        } catch (TimeoutException | ExecutionException exception) {
            call.cancel(true);
            throw new ExternalPlaceException(SOURCE_UNAVAILABLE, exception);
        }
    }

    private <T> T parse(HttpResponse<String> response, Class<T> type) {
        try {
            T body = jsonMapper.readValue(response.body(), type);
            if (body == null) {
                throw new ExternalPlaceException(SOURCE_UNAVAILABLE);
            }
            return body;
        } catch (JacksonException exception) {
            throw new ExternalPlaceException(SOURCE_UNAVAILABLE, exception);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SearchResponse(List<Location> results) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Location(Long id, String name, BigDecimal latitude, BigDecimal longitude,
                            @JsonProperty("feature_code") String type,
                            @JsonProperty("country_code") String countryCode,
                            @JsonProperty("admin1") String region,
                            @JsonProperty("admin2") String municipality) {
        boolean isAccepted() {
            return id != null && hasText(name) && latitude != null && longitude != null && hasText(countryCode)
                    && type != null && !type.equals(NEIGHBORHOOD_TYPE)
                    && (type.startsWith("PPL") || type.startsWith("PCL") || ACCEPTED_TYPES.contains(type));
        }

        ExternalDestinationData toData() {
            return new ExternalDestinationData(id.toString(), name, hasText(municipality) ? municipality : null,
                    hasText(region) ? region : null, countryCode, latitude, longitude);
        }

        private static boolean hasText(String value) {
            return value != null && !value.isBlank();
        }
    }
}

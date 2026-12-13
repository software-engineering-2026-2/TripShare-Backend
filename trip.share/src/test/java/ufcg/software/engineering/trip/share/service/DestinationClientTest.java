package ufcg.software.engineering.trip.share.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException.Reason.SOURCE_UNAVAILABLE;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;
import ufcg.software.engineering.trip.share.dto.ExternalDestinationData;
import ufcg.software.engineering.trip.share.exceptions.ExternalPlaceException;

/** Runs the client against a local HTTP server; the real provider is never called. */
class DestinationClientTest {
    private final List<URI> requests = Collections.synchronizedList(new ArrayList<>());
    private final CountDownLatch release = new CountDownLatch(1);
    private HttpServer server;
    private int status = 200;
    private String body = "{}";
    private boolean stallBody;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            requests.add(exchange.getRequestURI());
            byte[] content = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, content.length);
            if (stallBody) {
                // Headers are already sent: only a limit for the whole call can stop the wait.
                await();
            }
            try (var output = exchange.getResponseBody()) {
                output.write(content);
            }
        });
        server.start();
    }

    private void await() {
        try {
            release.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    @AfterEach
    void stop() {
        release.countDown();
        server.stop(0);
    }

    private DestinationClient client(Duration timeout) {
        return new DestinationClient("http://localhost:" + server.getAddress().getPort(), timeout,
                JsonMapper.builder().build());
    }

    private DestinationClient client() {
        return client(Duration.ofSeconds(5));
    }

    private static String location(int id, String type) {
        return """
                {"id":%d,"name":"Place %d","latitude":-7.23,"longitude":-35.88,"feature_code":"%s","country_code":"BR",
                 "country":"Brasil","admin1":"Region","admin2":"Municipality","population":10}
                """.formatted(id, id, type);
    }

    private static void assertUnavailable(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ExternalPlaceException.class,
                exception -> assertThat(exception.reason()).isEqualTo(SOURCE_UNAVAILABLE));
    }

    @Test
    void search_shouldSendTextLanguageLimitAndOptionalCountry() {
        client().search("São José & cia", "BR");
        client().search("Gramado", null);

        assertThat(requests.get(0).getPath()).isEqualTo("/search");
        assertThat(requests.get(0).getQuery())
                .isEqualTo("name=São+José+&+cia&count=10&language=pt&format=json&countryCode=BR");
        assertThat(requests.get(0).getRawQuery()).contains("%26+cia");
        assertThat(requests.get(1).getQuery()).isEqualTo("name=Gramado&count=10&language=pt&format=json");
    }

    @Test
    void search_mixedTypes_shouldKeepTownsIslandsStatesMunicipalitiesAndCountriesInOrder() {
        var types = List.of("PPL", "PPLX", "AIRP", "ISL", "ISLS", "ADM2", "ADM1", "PCLI", "PPLA2", "MT", "ADM3");
        var locations = new ArrayList<String>();
        for (int index = 0; index < types.size(); index++) {
            locations.add(location(index + 1, types.get(index)));
        }
        locations.add("{\"id\":90,\"name\":\"No coordinates\",\"feature_code\":\"PPL\",\"country_code\":\"BR\"}");
        locations.add("{\"id\":91,\"name\":\"No country\",\"feature_code\":\"PPL\",\"latitude\":1,\"longitude\":1}");
        body = "{\"results\":[" + String.join(",", locations) + "]}";

        assertThat(client().search("place", null)).extracting(ExternalDestinationData::externalId)
                .containsExactly("1", "4", "5", "6", "7", "8", "9");
    }

    @Test
    void search_shouldMapMunicipalityAndRegionAndKeepMissingValuesNull() {
        body = """
                {"results":[%s,{"id":2264397,"name":"Portugal","latitude":39.6945,"longitude":-8.13057,
                 "feature_code":"PCLI","country_code":"PT"}]}
                """.formatted(location(1, "PPL"));

        assertThat(client().search("place", null)).containsExactly(
                new ExternalDestinationData("1", "Place 1", "Municipality", "Region", "BR",
                        new BigDecimal("-7.23"), new BigDecimal("-35.88")),
                new ExternalDestinationData("2264397", "Portugal", null, null, "PT",
                        new BigDecimal("39.6945"), new BigDecimal("-8.13057")));
    }

    @Test
    void search_withoutResults_shouldReturnEmptyList() {
        body = "{\"generationtime_ms\":0.1}";
        assertThat(client().search("nowhere", null)).isEmpty();
    }

    @Test
    void findById_acceptedLocation_shouldReturnItsDataInPortuguese() {
        body = location(3403642, "PPL");
        assertThat(client().findById("3403642").orElseThrow().name()).isEqualTo("Place 3403642");
        assertThat(requests.get(0).toString()).isEqualTo("/get?id=3403642&language=pt&format=json");
    }

    @ParameterizedTest
    @ValueSource(strings = {"PPLX", "AIRP"})
    void findById_typeNotAccepted_shouldReturnEmpty(String type) {
        body = location(1, type);
        assertThat(client().findById("1")).isEmpty();
    }

    @Test
    void findById_unknownId_shouldReturnEmptyForTheProvider400() {
        status = 400;
        body = "{\"error\":true,\"reason\":\"Location ID not found.\"}";
        assertThat(client().findById("999999999")).isEmpty();
        assertUnavailable(() -> client().search("gramado", null));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"500|{}", "404|{}", "200|not json", "200|null"})
    void unexpectedResponse_shouldReportSourceUnavailable(int responseStatus, String responseBody) {
        status = responseStatus;
        body = responseBody;
        assertUnavailable(() -> client().search("gramado", null));
        assertUnavailable(() -> client().findById("1"));
    }

    @Test
    void refusedConnection_shouldReportSourceUnavailable() {
        var client = client();
        server.stop(0);
        assertUnavailable(() -> client.search("gramado", null));
    }

    @Test
    void responseBodySlowerThanTheLimit_shouldReportSourceUnavailable() {
        stallBody = true;
        long start = System.nanoTime();
        assertUnavailable(() -> client(Duration.ofMillis(300)).search("gramado", null));
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
    }
}

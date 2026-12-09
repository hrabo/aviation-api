package api.aviation.airport;

import api.aviation.airport.gateway.AirportGateway;
import api.aviation.airport.gateway.AirportResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"airport.lookup.workers=1", "airport.lookup.queue-capacity=0"})
@Import(AirportLookupSaturationTests.FakeProviderConfig.class)
class AirportLookupSaturationTests {

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private BlockingAirportGateway gateway;

    @Test
    void saturatedLookupReturns503WhileHealthRemainsResponsive() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            var first = client.sendAsync(request("/airports/KMCI"), HttpResponse.BodyHandlers.ofString());
            try {
                assertTrue(gateway.started.await(2, TimeUnit.SECONDS));
                long startedAt = System.nanoTime();
                assertEquals(503, client.send(request("/airports/EGLL"), HttpResponse.BodyHandlers.ofString()).statusCode());
                assertTrue(Duration.ofNanos(System.nanoTime() - startedAt).compareTo(Duration.ofSeconds(2)) < 0);
                assertEquals(200, client.send(request("/actuator/health"), HttpResponse.BodyHandlers.ofString()).statusCode());

                var scrape = client.send(request("/actuator/prometheus"), HttpResponse.BodyHandlers.ofString());
                assertEquals(200, scrape.statusCode());
                assertTrue(scrape.body().lines().anyMatch(line -> line.matches("airport_lookup_rejected_total 1(?:\\.0)?")),
                        "Expected one rejected lookup");
                assertTrue(scrape.body().contains("executor_active_threads{name=\"airportLookupExecutor\"} 1.0"),
                        "Expected one busy lookup worker");
            } finally {
                gateway.release.countDown();
            }
            assertEquals(200, first.get(2, TimeUnit.SECONDS).statusCode());
        }
    }

    private HttpRequest request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build();
    }

    static class FakeProviderConfig {
        @Bean
        @Primary
        BlockingAirportGateway blockingAirportGateway() {
            return new BlockingAirportGateway();
        }
    }

    static class BlockingAirportGateway implements AirportGateway {
        private final CountDownLatch started = new CountDownLatch(1);
        private final CountDownLatch release = new CountDownLatch(1);

        @Override
        public Optional<AirportResponse> findByIcao(String icao) {
            started.countDown();
            try {
                if (!release.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Test lookup did not resume");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(exception);
            }
            return Optional.of(new AirportResponse(icao, null, "Airport", null, null));
        }
    }
}

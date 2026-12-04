package api.aviation.airport.gateway;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.Test;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AviationAirportGatewayCircuitBreakerTests {

    private static final String URL = "https://aviationweather.gov/api/data/airport?ids=KMCI&format=json";

    @Test
    void usesConfiguredProviderUrlAndPath() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer provider = MockRestServiceServer.bindTo(builder).build();
        AviationAirportGateway gateway = new AviationAirportGateway(builder,
                CircuitBreaker.ofDefaults("aviationWeather"), retryTemplate(),
                new AviationAirportProperties("https://example.test", "/custom/airports"));
        provider.expect(requestTo("https://example.test/custom/airports?ids=KMCI&format=json"))
                .andExpect(header(HttpHeaders.USER_AGENT, "aviation-api/1.0"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertTrue(gateway.findByIcao("KMCI").isEmpty());
        provider.verify();
    }

    @Test
    void throttledLookupsOpenCircuitAndTwoTrialsCloseIt() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer provider = MockRestServiceServer.bindTo(builder).build();
        CircuitBreaker breaker = new ProviderCircuitBreakerConfig()
                .providerCircuitBreaker(10, 5, 50, Duration.ofSeconds(30), 2);
        AviationAirportGateway gateway = new AviationAirportGateway(builder, breaker, retryTemplate(), defaultProperties());

        for (int attempt = 0; attempt < 5; attempt++) {
            provider.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            provider.expect(requestTo(URL)).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        }
        for (int attempt = 0; attempt < 5; attempt++) {
            assertThrows(RestClientResponseException.class, () -> gateway.findByIcao("KMCI"));
        }
        assertEquals(CircuitBreaker.State.OPEN, breaker.getState());
        assertThrows(CallNotPermittedException.class, () -> gateway.findByIcao("KMCI"));

        breaker.transitionToHalfOpenState();
        for (int attempt = 0; attempt < 2; attempt++) {
            assertTrue(gateway.findByIcao("KMCI").isEmpty());
        }
        assertEquals(CircuitBreaker.State.CLOSED, breaker.getState());
        provider.verify();
    }

    @Test
    void exhaustedRetriesCountAsOneFailedLookup() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer provider = MockRestServiceServer.bindTo(builder).build();
        CircuitBreaker breaker = new ProviderCircuitBreakerConfig()
                .providerCircuitBreaker(10, 1, 50, Duration.ofSeconds(30), 2);
        AviationAirportGateway gateway = new AviationAirportGateway(builder, breaker, retryTemplate(), defaultProperties());
        for (int attempt = 0; attempt < 3; attempt++) {
            provider.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        }

        assertThrows(RestClientException.class, () -> gateway.findByIcao("KMCI"));

        assertEquals(1, breaker.getMetrics().getNumberOfFailedCalls());
        assertEquals(CircuitBreaker.State.OPEN, breaker.getState());
        provider.verify();
    }

    @Test
    void providerClientErrorDoesNotOpenCircuit() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer provider = MockRestServiceServer.bindTo(builder).build();
        CircuitBreaker breaker = new ProviderCircuitBreakerConfig()
                .providerCircuitBreaker(10, 1, 50, Duration.ofSeconds(30), 2);
        AviationAirportGateway gateway = new AviationAirportGateway(builder, breaker, retryTemplate(), defaultProperties());
        provider.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThrows(RestClientResponseException.class, () -> gateway.findByIcao("KMCI"));

        assertEquals(0, breaker.getMetrics().getNumberOfFailedCalls());
        assertEquals(CircuitBreaker.State.CLOSED, breaker.getState());
        provider.verify();
    }
    private static RetryTemplate retryTemplate() {
        return new ProviderRetryConfig().providerRetryTemplate(new ProviderRetryConfig.RetrySettings(
                2, Duration.ofMillis(200), Duration.ofMillis(100), 2, Duration.ofSeconds(1), Duration.ofSeconds(6)));
    }

    private static AviationAirportProperties defaultProperties() {
        return new AviationAirportProperties("https://aviationweather.gov", "/api/data/airport");
    }
}

package api.aviation.airport.gateway;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.ObjectUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Optional;

@Component
public class AviationAirportGateway implements AirportGateway {

    private final RestClient restClient;
    private final CircuitBreaker circuitBreaker;
    private final RetryTemplate retryTemplate;
    private final String airportPath;

    public AviationAirportGateway(RestClient.Builder builder, CircuitBreaker circuitBreaker, RetryTemplate retryTemplate,
                                  AviationAirportProperties properties) {
        this.restClient = builder
                .baseUrl(properties.baseUrl())
                .defaultHeader(HttpHeaders.USER_AGENT, "aviation-api/1.0")
                .build();
        this.circuitBreaker = circuitBreaker;
        this.retryTemplate = retryTemplate;
        this.airportPath = properties.path();
    }

    @Override
    public Optional<AirportResponse> findByIcao(String icao) {
        WeatherAirport[] airports = circuitBreaker.executeSupplier(
                () -> retryTemplate.invoke(() -> getAirports(icao)));

        if (ObjectUtils.isEmpty(airports)) {
            return Optional.empty();
        }

        return Optional.of(toAirportResponse(airports[0]));
    }

    private static AirportResponse toAirportResponse(WeatherAirport airport) {
        return new AirportResponse(
                airport.icaoId(),
                airport.iataId(),
                airport.name(),
                airport.lat(),
                airport.lon()
        );
    }

    private WeatherAirport[] getAirports(String icao) {
        try {
            return restClient.get()
                    .uri(uri -> uri.path(airportPath)
                            .queryParam("ids", icao)
                            .queryParam("format", "json")
                            .build())
                    .retrieve()
                    .body(WeatherAirport[].class);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().is5xxServerError()) {
                throw new RetryableProviderException(exception);
            }
            throw exception;
        }
    }

    static class RetryableProviderException extends RestClientException {

        private RetryableProviderException(Throwable cause) {
            super("Provider server error", cause);
        }
    }

    public record WeatherAirport(String icaoId, String iataId, String name, Double lat, Double lon) {
    }
}

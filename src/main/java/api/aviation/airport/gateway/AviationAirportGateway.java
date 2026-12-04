package api.aviation.airport.gateway;

import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.Optional;

@Component
public class AviationAirportGateway implements AirportGateway {

    private final RestClient restClient;
    private final RetryTemplate retryTemplate = new RetryTemplate(createRetryPolicy());

    public AviationAirportGateway(RestClient.Builder builder) {
        this.restClient = builder
                .baseUrl("https://aviationweather.gov")
                .build();
    }

    @Override
    public Optional<AirportResponse> findByIcao(String icao) {
        WeatherAirport[] airports = retryTemplate.invoke(() -> getAirports(icao));

        if (airports == null || airports.length == 0) {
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
                    .uri(uri -> uri.path("/api/data/airport")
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

    private static RetryPolicy createRetryPolicy() {
        return RetryPolicy.builder()
                .includes(ResourceAccessException.class, RetryableProviderException.class)
                .maxRetries(2)
                .delay(Duration.ofMillis(200))
                .jitter(Duration.ofMillis(100))
                .multiplier(2)
                .maxDelay(Duration.ofSeconds(1))
                .timeout(Duration.ofSeconds(6))
                .build();
    }

    private static class RetryableProviderException extends RestClientException {

        private RetryableProviderException(Throwable cause) {
            super("Provider server error", cause);
        }
    }

    public record WeatherAirport(String icaoId, String iataId, String name, Double lat, Double lon) {
    }
}

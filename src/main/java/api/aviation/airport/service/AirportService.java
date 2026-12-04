package api.aviation.airport.service;

import api.aviation.airport.api.AirportDetailsResponse;
import api.aviation.airport.gateway.AirportGateway;
import api.aviation.airport.gateway.AirportResponse;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;

@Service
public class AirportService {

    private final AirportGateway airportGateway;

    public AirportService(AirportGateway airportGateway) {
        this.airportGateway = airportGateway;
    }

    public AirportDetailsResponse findByIcao(String icao) {
        AirportResponse airport;
        try {
            airport = airportGateway.findByIcao(icao)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Airport not found"));
        } catch (CallNotPermittedException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Airport provider is temporarily unavailable");
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 429) {
                throw new ProviderThrottledException(validRetryAfter(exception.getResponseHeaders()));
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid airport provider response");
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid airport provider response");
        }
        if (!icao.equals(airport.icao()) || airport.name() == null || airport.name().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid airport data");
        }
        AirportDetailsResponse.Location location = isLocationValid(airport)
                ? new AirportDetailsResponse.Location(airport.latitude(), airport.longitude())
                : null;
        return new AirportDetailsResponse(
                airport.icao(),
                airport.iata(),
                airport.name(),
                location
        );
    }

    private static boolean isLocationValid(AirportResponse airport) {
        return airport.latitude() != null && airport.longitude() != null;
    }

    private static Optional<String> validRetryAfter(HttpHeaders headers) {
        String value = headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER);
        if (value == null) {
            return Optional.empty();
        }
        value = value.trim();
        if (value.matches("[0-9]+")) {
            return Optional.of(value);
        }
        try {
            ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME);
            return Optional.of(value);
        } catch (DateTimeParseException exception) {
            return Optional.empty();
        }
    }

    private static class ProviderThrottledException extends ResponseStatusException {
        private final HttpHeaders headers = new HttpHeaders();

        private ProviderThrottledException(Optional<String> retryAfter) {
            super(HttpStatus.SERVICE_UNAVAILABLE, "Airport provider is throttling requests");
            retryAfter.ifPresent(value -> headers.set(HttpHeaders.RETRY_AFTER, value));
        }

        @Override
        public HttpHeaders getHeaders() {
            return headers;
        }
    }
}

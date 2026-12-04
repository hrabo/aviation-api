package api.aviation.airport.service;

import api.aviation.airport.api.AirportDetailsResponse;
import api.aviation.airport.gateway.AirportGateway;
import api.aviation.airport.gateway.AirportResponse;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AirportServiceTests {

    @Test
    void mapsOpenCircuitToServiceUnavailable() {
        CircuitBreaker breaker = CircuitBreaker.ofDefaults("aviationWeather");
        AirportGateway gateway = icao -> {
            throw CallNotPermittedException.createCallNotPermittedException(breaker);
        };

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new AirportService(gateway).findByIcao("KMCI"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
    }

    @Test
    void omitsLocationWhenCoordinateIsMissing() {
        AirportGateway gateway = icao -> Optional.of(
                new AirportResponse("KMCI", null, "KANSAS CITY INTL", null, -94.7139)
        );
        AirportService service = new AirportService(gateway);

        AirportDetailsResponse airport = service.findByIcao("KMCI");

        assertNull(airport.iata());
        assertNull(airport.location());
    }

    @ParameterizedTest
    @CsvSource({"91.0, -94.7139", "39.2976, 181.0"})
    void returnsPresentCoordinatesWithoutRangeValidation(double latitude, double longitude) {
        AirportGateway gateway = icao -> Optional.of(
                new AirportResponse("KMCI", "MCI", "KANSAS CITY INTL", latitude, longitude)
        );

        AirportDetailsResponse airport = new AirportService(gateway).findByIcao("KMCI");

        assertNotNull(airport.location());
        assertEquals(latitude, airport.location().latitude());
        assertEquals(longitude, airport.location().longitude());
    }
}

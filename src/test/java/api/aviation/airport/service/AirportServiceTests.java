package api.aviation.airport.service;

import api.aviation.airport.api.AirportDetailsResponse;
import api.aviation.airport.gateway.AirportGateway;
import api.aviation.airport.gateway.AirportResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class AirportServiceTests {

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

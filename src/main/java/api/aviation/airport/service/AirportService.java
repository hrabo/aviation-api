package api.aviation.airport.service;

import api.aviation.airport.api.AirportDetailsResponse;
import api.aviation.airport.gateway.AirportGateway;
import api.aviation.airport.gateway.AirportResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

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
}

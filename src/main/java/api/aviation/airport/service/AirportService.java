package api.aviation.airport.service;

import api.aviation.airport.api.AirportDetailsResponse;
import api.aviation.airport.gateway.AirportGateway;
import api.aviation.airport.gateway.AirportResponse;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AirportService {

    private static final Logger log = LoggerFactory.getLogger(AirportService.class);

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
            log.warn("Airport provider circuit is open");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Airport provider is temporarily unavailable");
        }
        if (!icao.equals(airport.icao()) || airport.name() == null || airport.name().isBlank()) {
            log.warn("Airport provider returned invalid airport data");
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid airport data");
        }
        AirportDetailsResponse.Location location = airport.latitude() != null && airport.longitude() != null
                ? new AirportDetailsResponse.Location(airport.latitude(), airport.longitude())
                : null;
        return new AirportDetailsResponse(
                airport.icao(),
                airport.iata(),
                airport.name(),
                location
        );
    }
}

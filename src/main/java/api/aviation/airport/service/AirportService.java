package api.aviation.airport.service;

import api.aviation.airport.api.AirportDetailsResponse;
import api.aviation.airport.gateway.AirportGateway;
import api.aviation.airport.gateway.AirportResponse;
import org.springframework.stereotype.Service;

@Service
public class AirportService {

    private final AirportGateway airportGateway;

    public AirportService(AirportGateway airportGateway) {
        this.airportGateway = airportGateway;
    }

    public AirportDetailsResponse findByIcao(String icao) {
        AirportResponse airport = airportGateway.findByIcao(icao).orElseThrow();
        return new AirportDetailsResponse(
                airport.icao(),
                airport.iata(),
                airport.name(),
                new AirportDetailsResponse.Location(airport.latitude(), airport.longitude())
        );
    }
}

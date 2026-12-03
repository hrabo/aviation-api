package api.aviation.airport.service;

import api.aviation.airport.gateway.AirportGateway;
import org.springframework.stereotype.Service;

@Service
public class AirportService {

    private final AirportGateway airportGateway;

    public AirportService(AirportGateway airportGateway) {
        this.airportGateway = airportGateway;
    }
}

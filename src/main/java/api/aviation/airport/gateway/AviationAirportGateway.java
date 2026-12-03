package api.aviation.airport.gateway;

import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class AviationAirportGateway implements  AirportGateway {

    @Override
    public Optional<AirportResponse> findByIcao(String icao) {
        return Optional.empty();
    }
}

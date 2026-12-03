package api.aviation.airport.gateway;

import java.util.Optional;

public interface AirportGateway {

    Optional<AirportResponse> findByIcao(String icao);
}

package api.aviation.airport.api;

import api.aviation.airport.service.AirportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.Callable;

@RestController
public class AirportController {

    private final AirportService airportService;

    public AirportController(AirportService airportService) {
        this.airportService = airportService;
    }

    @GetMapping("/airports/{icao}")
    public Callable<AirportDetailsResponse> findBy(@PathVariable String icao) {
        return () -> airportService.findByIcao(icao);
    }
}

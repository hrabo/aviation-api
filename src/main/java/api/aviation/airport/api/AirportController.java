package api.aviation.airport.api;

import api.aviation.airport.service.AirportService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.concurrent.Callable;

@RestController
public class AirportController {

    private final AirportService airportService;

    public AirportController(AirportService airportService) {
        this.airportService = airportService;
    }

    @GetMapping("/airports/{icao}")
    public Callable<AirportDetailsResponse> findBy(@PathVariable String icao) {
        validate(icao);
        String normalizedIcao = icao.toUpperCase(Locale.ROOT);
        return () -> airportService.findByIcao(normalizedIcao);
    }

    private static void validate(String icao) {
        if (!icao.matches("[A-Za-z]{4}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ICAO must contain four ASCII letters");
        }
    }
}

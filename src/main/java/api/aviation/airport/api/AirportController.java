package api.aviation.airport.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.Callable;

@RestController
public class AirportController {

    @GetMapping("/airports/{icao}")
    public Callable<AirportDetailsResponse> findBy(@PathVariable String icao) {
        return () -> new AirportDetailsResponse("MCKI", "Kansas", "lat long");
    }
}

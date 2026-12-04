package api.aviation.airport.gateway;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Optional;

@Component
public class AviationAirportGateway implements AirportGateway {

    private final RestClient restClient;

    public AviationAirportGateway(RestClient.Builder builder) {
        this.restClient = builder.baseUrl("https://aviationweather.gov").build();
    }

    @Override
    public Optional<AirportResponse> findByIcao(String icao) {
        WeatherAirport[] airports = restClient.get()
                .uri(uri -> uri.path("/api/data/airport")
                        .queryParam("ids", icao)
                        .queryParam("format", "json")
                        .build())
                .retrieve()
                .body(WeatherAirport[].class);

        if (airports == null || airports.length == 0) {
            return Optional.empty();
        }

        WeatherAirport airport = airports[0];
        return Optional.of(new AirportResponse(
                airport.icaoId(),
                airport.iataId(),
                airport.name(),
                Double.parseDouble(airport.lat()),
                Double.parseDouble(airport.lon())
        ));
    }

    public record WeatherAirport(String icaoId, String iataId, String name, String lat, String lon) {
    }
}

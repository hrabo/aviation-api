package api.aviation.airport.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("airport.provider")
public record AviationAirportProperties(
        @DefaultValue("https://aviationweather.gov") String baseUrl,
        @DefaultValue("/api/data/airport") String path) {
}

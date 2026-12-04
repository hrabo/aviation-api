package api.aviation.airport.gateway;

public record AirportResponse(String icao, String iata, String name, double latitude, double longitude) {
}

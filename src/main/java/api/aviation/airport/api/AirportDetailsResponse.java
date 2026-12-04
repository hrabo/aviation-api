package api.aviation.airport.api;

public record AirportDetailsResponse(String icao, String iata, String name, Location location) {

    public record Location(double latitude, double longitude) {
    }
}

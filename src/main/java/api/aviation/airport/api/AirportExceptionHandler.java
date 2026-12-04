package api.aviation.airport.api;

import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.io.IOException;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;

@RestControllerAdvice
class AirportExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(AirportExceptionHandler.class);

    @ExceptionHandler(RestClientException.class)
    void handleProviderFailure(RestClientException exception, HttpServletResponse response) throws IOException {
        if (exception instanceof RestClientResponseException providerResponse
                && providerResponse.getStatusCode().value() == 429) {
            log.warn("Airport provider throttled requests (429)");
            validRetryAfter(providerResponse.getResponseHeaders())
                    .ifPresent(value -> response.setHeader(HttpHeaders.RETRY_AFTER, value));
            response.sendError(HttpStatus.SERVICE_UNAVAILABLE.value(), "Airport provider is throttling requests");
            return;
        }
        log.warn("Airport provider lookup failed: {}", exception.getClass().getSimpleName());
        response.sendError(HttpStatus.BAD_GATEWAY.value(), "Invalid airport provider response");
    }

    @ExceptionHandler(TaskRejectedException.class)
    ResponseEntity<Void> handleRejectedLookup(TaskRejectedException exception) {
        log.warn("Airport lookup worker pool is full");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
    }

    private static Optional<String> validRetryAfter(HttpHeaders headers) {
        String value = headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER);
        if (value == null) {
            return Optional.empty();
        }
        value = value.trim();
        if (value.matches("[0-9]+")) {
            return Optional.of(value);
        }
        try {
            ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME);
            return Optional.of(value);
        } catch (DateTimeParseException exception) {
            return Optional.empty();
        }
    }
}

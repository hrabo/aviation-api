package api.aviation.airport.api;

import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class AirportExceptionHandler {

    @ExceptionHandler(TaskRejectedException.class)
    ResponseEntity<Void> handleRejectedLookup(TaskRejectedException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
    }
}

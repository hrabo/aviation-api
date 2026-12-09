package api.aviation.airport.gateway;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetricsPublisher;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;

@Configuration
class ProviderCircuitBreakerConfig {

    @Bean
    CircuitBreaker providerCircuitBreaker(
            @Value("${airport.provider.circuit-breaker.window-size:10}") int windowSize,
            @Value("${airport.provider.circuit-breaker.minimum-calls:5}") int minimumCalls,
            @Value("${airport.provider.circuit-breaker.failure-rate-threshold:50}") float failureRateThreshold,
            @Value("${airport.provider.circuit-breaker.open-duration:30s}") Duration openDuration,
            @Value("${airport.provider.circuit-breaker.half-open-calls:2}") int halfOpenCalls) {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowSize(windowSize)
                .minimumNumberOfCalls(minimumCalls)
                .failureRateThreshold(failureRateThreshold)
                .waitDurationInOpenState(openDuration)
                .permittedNumberOfCallsInHalfOpenState(halfOpenCalls)
                .recordException(exception -> exception instanceof AviationAirportGateway.RetryableProviderException
                        || exception instanceof ResourceAccessException
                        || exception instanceof RestClientResponseException response
                        && response.getStatusCode().value() == 429)
                .build();
        return CircuitBreaker.of("aviationWeather", config);
    }

    @Bean
    MeterBinder providerCircuitBreakerMetrics(CircuitBreaker circuitBreaker) {
        return registry -> new TaggedCircuitBreakerMetricsPublisher(registry).publishMetrics(circuitBreaker);
    }
}

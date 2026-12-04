package api.aviation.airport.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.web.client.ResourceAccessException;

import java.time.Duration;

@Configuration
class ProviderRetryConfig {

    @Bean
    RetryTemplate providerRetryTemplate(
            @Value("${airport.provider.retry.max-retries:2}") int maxRetries,
            @Value("${airport.provider.retry.delay:200ms}") Duration delay,
            @Value("${airport.provider.retry.jitter:100ms}") Duration jitter,
            @Value("${airport.provider.retry.multiplier:2}") double multiplier,
            @Value("${airport.provider.retry.max-delay:1s}") Duration maxDelay,
            @Value("${airport.provider.retry.timeout:6s}") Duration timeout) {
        RetryPolicy policy = RetryPolicy.builder()
                .includes(ResourceAccessException.class, AviationAirportGateway.RetryableProviderException.class)
                .maxRetries(maxRetries)
                .delay(delay)
                .jitter(jitter)
                .multiplier(multiplier)
                .maxDelay(maxDelay)
                .timeout(timeout)
                .build();
        return new RetryTemplate(policy);
    }
}

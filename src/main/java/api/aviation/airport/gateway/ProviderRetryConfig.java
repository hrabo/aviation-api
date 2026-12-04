package api.aviation.airport.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.web.client.ResourceAccessException;

import java.time.Duration;

@Configuration
@EnableConfigurationProperties(ProviderRetryConfig.RetrySettings.class)
class ProviderRetryConfig {

    @Bean
    RetryTemplate providerRetryTemplate(RetrySettings settings) {
        RetryPolicy policy = RetryPolicy.builder()
                .includes(ResourceAccessException.class, AviationAirportGateway.RetryableProviderException.class)
                .maxRetries(settings.maxRetries())
                .delay(settings.delay())
                .jitter(settings.jitter())
                .multiplier(settings.multiplier())
                .maxDelay(settings.maxDelay())
                .timeout(settings.timeout())
                .build();
        return new RetryTemplate(policy);
    }

    @ConfigurationProperties("airport.provider.retry")
    record RetrySettings(
            @DefaultValue("2") int maxRetries,
            @DefaultValue("200ms") Duration delay,
            @DefaultValue("100ms") Duration jitter,
            @DefaultValue("2") double multiplier,
            @DefaultValue("1s") Duration maxDelay,
            @DefaultValue("6s") Duration timeout) {
    }
}

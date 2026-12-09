package api.aviation.airport.api;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Duration;
import java.util.concurrent.ThreadPoolExecutor;

@Configuration
class AirportAsyncConfig {

    public static final String AIRPORT_LOOKUP = "airport-lookup-";

    @Bean
    ThreadPoolTaskExecutor airportLookupExecutor(
            @Value("${airport.lookup.workers:8}") int workers,
            @Value("${airport.lookup.queue-capacity:0}") int queueCapacity,
            MeterRegistry meterRegistry) {
        if (workers < 1 || queueCapacity < 0) {
            throw new IllegalArgumentException("Airport lookup workers must be positive and queue capacity nonnegative");
        }
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(workers);
        executor.setMaxPoolSize(workers);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix(AIRPORT_LOOKUP);
        Counter rejectedLookups = meterRegistry.counter("airport.lookup.rejected");
        var abortPolicy = new ThreadPoolExecutor.AbortPolicy();
        executor.setRejectedExecutionHandler((task, pool) -> {
            rejectedLookups.increment();
            abortPolicy.rejectedExecution(task, pool);
        });
        return executor;
    }

    @Bean
    WebMvcConfigurer airportAsyncConfigurer(@Qualifier("airportLookupExecutor") ThreadPoolTaskExecutor executor,
                                           @Value("${airport.lookup.async-timeout:6s}") Duration asyncTimeout) {
        return new WebMvcConfigurer() {
            @Override
            public void configureAsyncSupport(@NonNull AsyncSupportConfigurer configurer) {
                configurer.setTaskExecutor(executor);
                configurer.setDefaultTimeout(asyncTimeout.toMillis());
            }
        };
    }
}

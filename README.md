# Airport Aviation API

A small Spring Boot service that looks up airport details by ICAO using the [Aviation Weather Data API](https://aviationweather.gov/data/api/).

## Requirements

- Java 25
- Maven or the included Maven Wrapper

## Run

From the `aviation-api` directory:

```shell
./mvnw spring-boot:run
```

On Windows, run `mvnw.cmd spring-boot:run`.

## Endpoint

`GET /airports/{icao}`

`icao` must contain exactly four ASCII letters. Lowercase input is accepted and normalized to uppercase. A successful response has content type `application/json`:

```http
GET /airports/KMCI
```

```json
{
  "icao": "KMCI",
  "iata": "MCI",
  "name": "KANSAS CITY/KANSAS CITY INTL",
  "location": {
    "latitude": 39.2976,
    "longitude": -94.7139
  }
}
```

| Field | Type | Meaning |
| --- | --- | --- |
| `icao` | string | Four-letter ICAO code from the matching provider record. |
| `iata` | string or `null` | IATA code when the provider supplies one. |
| `name` | string | Airport name from the provider. |
| `location` | object or `null` | Present only when both coordinates are supplied. |
| `location.latitude` | number | Latitude in decimal degrees. |
| `location.longitude` | number | Longitude in decimal degrees. |

When optional data is unavailable, the response includes explicit `null` values, for example:

```json
{
  "icao": "KMCI",
  "iata": null,
  "name": "KANSAS CITY INTL",
  "location": null
}
```

### Status codes

| Status | Meaning |
| --- | --- |
| `200 OK` | Airport found. |
| `400 Bad Request` | ICAO is not exactly four ASCII letters. |
| `404 Not Found` | Provider returned no matching airport. |
| `502 Bad Gateway` | Provider connection or read timed out, the provider returned another error, or its airport data was invalid. |
| `503 Service Unavailable` | Provider throttled the service, the provider circuit is open, or the lookup worker pool is full. A valid provider `Retry-After` header is forwarded for throttling when supplied. |

Errors do not include provider response bodies or internal exception details. Error bodies are not a stable API contract. A throttling response can include:

```http
HTTP/1.1 503 Service Unavailable
Retry-After: 17
```

The provider may omit `Retry-After`; when present, the service forwards it only if it contains valid delay seconds or an HTTP date.

#### Possible improvement: consistent error responses

Introduce one documented JSON error response for `400`, `404`, `502`, and `503`, for example:

```json
{
  "code": "UPSTREAM_UNAVAILABLE",
  "message": "Airport data is temporarily unavailable"
}
```

Give each error condition a stable code and a safe message. Keep provider response bodies and internal exception details out of the response. This format is a proposal; the current service does not return it consistently.

## Resilience and configuration

The provider endpoint uses `airport.provider.base-url` (default `https://aviationweather.gov`) and `airport.provider.path` (default `/api/data/airport`). Configure them only with a trusted endpoint. Spring `RestClient` uses a 2 second connect timeout and a 1 second read timeout, configured with `spring.http.clients.connect-timeout` and `spring.http.clients.read-timeout`.

### Retry

Connection failures and provider `5xx` responses are retried up to two times after the first attempt. Delays use exponential backoff and jitter. Provider `429` responses, other `4xx` responses, and empty results are not retried.

| Property (prefix `airport.provider.retry.`) | Default |
| --- | --- |
| `max-retries` | `2` |
| `delay` | `200ms` |
| `jitter` | `100ms` |
| `multiplier` | `2` |
| `max-delay` | `1s` |
| `timeout` | `6s` |

### Bulkhead

Blocking lookups run on a dedicated MVC async worker pool, leaving servlet request threads available. The default pool has 8 workers and no queue. When every worker is busy, another lookup receives `503` without waiting in a queue. A positive queue capacity allows requests to wait for a worker. The MVC async timeout defaults to 6 seconds.

| Property | Default |
| --- | --- |
| `airport.lookup.workers` | `8` |
| `airport.lookup.queue-capacity` | `0` |
| `airport.lookup.async-timeout` | `6s` |

### Circuit breaker

One circuit breaker covers each complete provider lookup, including its retries. Exhausted connection failures, provider `5xx`, and provider `429` count as failures. After the failure threshold is reached, new lookups receive `503` until the open period ends. The breaker then permits two trial calls. Its state is local to each service instance.

| Property (prefix `airport.provider.circuit-breaker.`) | Default |
| --- | --- |
| `window-size` | `10` lookups |
| `minimum-calls` | `5` lookups |
| `failure-rate-threshold` | `50` percent |
| `open-duration` | `30s` |
| `half-open-calls` | `2` |

### Fallback

There is no data fallback. If the provider is unavailable and the lookup cannot be completed, the service returns an error rather than inventing airport details. A possible future fallback is a bounded cache of previously validated airport responses, with a short freshness limit. Only complete records should be served from that cache; a request ICAO alone is not enough to build the documented response.


### Outbound RateLimit

The service has no outbound rate limiter, so it cannot guarantee compliance with the provider's request limit. Lookup results are not cached. `GET /actuator/health` is exposed for service health checks.

## Monitoring

Prometheus can scrape `GET /actuator/prometheus` on the application port. Spring Boot records each outbound provider attempt, including retries, in `http_client_requests_seconds_count`. With the default provider URL, `client_name="aviationweather.gov"` identifies those calls. The `status` label distinguishes provider `500` and `429` responses. One failed lookup can produce several provider `500` responses because of retries.

Spring Boot also records client requests in `http_server_requests_seconds_count`, grouped by response `status` and the route template `uri="/airports/{icao}"`. Timers also export duration sums. ICAO values are not metric labels, so the number of time series does not grow with the number of airports queried.

Example PromQL queries for the default provider URL:

```promql
sum(increase(http_client_requests_seconds_count{client_name="aviationweather.gov",status="500"}[5m]))
sum(increase(http_client_requests_seconds_count{client_name="aviationweather.gov",status="429"}[5m]))
sum(rate(http_client_requests_seconds_count{client_name="aviationweather.gov"}[5m]))
sum by (status) (rate(http_server_requests_seconds_count{uri="/airports/{icao}"}[5m]))
```

These show provider failures, throttling, outbound traffic, and client response rates. They help assess whether a cache is worth investigating, but do not measure repeated lookups or cache hit rate. If the provider base URL changes, update the `client_name` filter. Scrape each service instance and restrict access to `/actuator/prometheus` at the deployment network or proxy; this application does not authenticate that endpoint.

Resilience4j exports the Aviation Weather circuit breaker to the same endpoint. The active state has a value of `1`. The rejection counter counts lookups blocked by the breaker before any provider request is made.

```promql
resilience4j_circuitbreaker_state{name="aviationWeather",state="open"}
sum(increase(resilience4j_circuitbreaker_not_permitted_calls_total{name="aviationWeather"}[5m]))
```

For `airportLookupExecutor`, `executor_active_threads` shows busy workers, `executor_pool_max_threads` shows the worker limit, and `executor_queued_tasks` shows waiting lookups. The queue stays at zero with the default configuration. Use this query to count lookups rejected by the pool over the last five minutes.

```promql
sum(increase(airport_lookup_rejected_total[5m]))
```

## Test and package

```shell
./mvnw test
./mvnw package
```

On Windows, use `mvnw.cmd test` and `mvnw.cmd package`.

The tests follow the unit, integration, and component testing levels described in [Testing Strategies in a Microservice Architecture](https://martinfowler.com/articles/microservice-testing/).

Service unit tests check business logic in isolation. 

Gateway integration tests check the HTTP request and the interaction of the gateway, retry policy, and circuit breaker using a stubbed provider. 

Component tests exercise the application endpoint with stubbed provider responses; a local HTTP test checks fast overload rejection and health responsiveness. No test calls the live Aviation Weather service, so these tests do not verify its live API contract.

## AI Generated

I used AI generated code for Tests, for Spring configurations, for the complex gateway exception handling for the README
and to review my changes and grill me with questions. I've implemented the answers for the grill me.

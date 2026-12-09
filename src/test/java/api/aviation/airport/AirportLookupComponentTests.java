package api.aviation.airport;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restclient.test.autoconfigure.AutoConfigureMockRestServiceServer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureMockRestServiceServer
class AirportLookupComponentTests {

    @Autowired
    private CircuitBreaker circuitBreaker;

    @BeforeEach
    void resetCircuitBreaker() {
        circuitBreaker.reset();
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MockRestServiceServer provider;

    @Test
    void returnsAirportDetailsFromProvider() throws Exception {
        provider.expect(requestTo("https://aviationweather.gov/api/data/airport?ids=KMCI&format=json"))
                .andRespond(withSuccess("""
                        [{"icaoId":"KMCI","iataId":"MCI","name":"KANSAS CITY INTL",
                          "lat":39.2976,"lon":-94.7139}]
                        """, MediaType.APPLICATION_JSON));

        MvcResult request = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.icao").value("KMCI"))
                .andExpect(jsonPath("$.iata").value("MCI"))
                .andExpect(jsonPath("$.name").value("KANSAS CITY INTL"))
                .andExpect(jsonPath("$.location.latitude").value(39.2976))
                .andExpect(jsonPath("$.location.longitude").value(-94.7139));

        provider.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"KMC", "KMCII", "K1CI", "ÄBCD"})
    void rejectsInvalidIcaoWithoutCallingProvider(String icao) throws Exception {
        mockMvc.perform(get("/airports/{icao}", icao))
                .andExpect(status().isBadRequest());

        provider.verify();
    }

    @Test
    void normalizesLowercaseIcaoBeforeProviderLookup() throws Exception {
        provider.expect(requestTo("https://aviationweather.gov/api/data/airport?ids=KMCI&format=json"))
                .andRespond(withSuccess("""
                        [{"icaoId":"KMCI","iataId":"MCI","name":"KANSAS CITY INTL",
                          "lat":39.2976,"lon":-94.7139}]
                        """, MediaType.APPLICATION_JSON));

        MvcResult request = mockMvc.perform(get("/airports/kmci"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.icao").value("KMCI"));

        provider.verify();
    }

    @Test
    void returnsNotFoundWhenProviderHasNoContent() throws Exception {
        provider.expect(requestTo("https://aviationweather.gov/api/data/airport?ids=KMCI&format=json"))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        MvcResult request = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(request))
                .andExpect(status().isNotFound());

        provider.verify();
    }

    @Test
    void returnsNotFoundWhenProviderReturnsEmptyArray() throws Exception {
        provider.expect(requestTo("https://aviationweather.gov/api/data/airport?ids=KMCI&format=json"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        MvcResult request = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(request))
                .andExpect(status().isNotFound());

        provider.verify();
    }

    @Test
    void returnsNullIataAndLocationWhenProviderOmitsThem() throws Exception {
        provider.expect(requestTo("https://aviationweather.gov/api/data/airport?ids=KMCI&format=json"))
                .andRespond(withSuccess("""
                        [{"icaoId":"KMCI","name":"KANSAS CITY INTL","lon":-94.7139}]
                        """, MediaType.APPLICATION_JSON));

        MvcResult request = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.icao").value("KMCI"))
                .andExpect(jsonPath("$.iata").value(nullValue()))
                .andExpect(jsonPath("$.location").value(nullValue()));

        provider.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\":\"KANSAS CITY INTL\"}",
            "{\"icaoId\":\"KORD\",\"name\":\"KANSAS CITY INTL\"}",
            "{\"icaoId\":\"KMCI\",\"name\":\"   \"}"
    })
    void rejectsProviderAirportWithoutMatchingIcaoAndName(String airport) throws Exception {
        provider.expect(requestTo("https://aviationweather.gov/api/data/airport?ids=KMCI&format=json"))
                .andRespond(withSuccess("[" + airport + "]", MediaType.APPLICATION_JSON));

        MvcResult request = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(request))
                .andExpect(status().isBadGateway())
                .andExpect(content().string(not(containsString("KANSAS CITY INTL"))));

        provider.verify();
    }

    @Test
    void rejectsMalformedProviderJsonWithoutLeakingIt() throws Exception {
        provider.expect(requestTo("https://aviationweather.gov/api/data/airport?ids=KMCI&format=json"))
                .andRespond(withSuccess("[{bad-secret]", MediaType.APPLICATION_JSON));

        MvcResult request = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(request))
                .andExpect(status().isBadGateway())
                .andExpect(content().string(not(containsString("bad-secret"))));

        provider.verify();
    }

    @Test
    void retriesProviderServerErrorsThenReturnsAirport() throws Exception {
        String url = "https://aviationweather.gov/api/data/airport?ids=KMCI&format=json";
        provider.expect(requestTo(url)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        provider.expect(requestTo(url)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        provider.expect(requestTo(url)).andRespond(withSuccess("""
                [{"icaoId":"KMCI","iataId":"MCI","name":"KANSAS CITY INTL",
                  "lat":39.2976,"lon":-94.7139}]
                """, MediaType.APPLICATION_JSON));

        MvcResult request = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.icao").value("KMCI"));
        provider.verify();
    }

    @Test
    void doesNotRetryProviderClientError() throws Exception {
        provider.expect(requestTo("https://aviationweather.gov/api/data/airport?ids=KMCI&format=json"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));

        MvcResult request = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(request)).andExpect(status().isBadGateway());
        provider.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"17", "Wed, 21 Oct 2015 07:28:00 GMT"})
    void returnsServiceUnavailableAndRetryAfterWhenProviderThrottles(String retryAfter) throws Exception {
        provider.expect(requestTo("https://aviationweather.gov/api/data/airport?ids=KMCI&format=json"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", retryAfter));

        MvcResult request = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(request))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", retryAfter));
        provider.verify();
    }

    @Test
    void omitsRetryAfterWhenProviderDoesNotSupplyIt() throws Exception {
        provider.expect(requestTo("https://aviationweather.gov/api/data/airport?ids=KMCI&format=json"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        MvcResult request = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(request))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().doesNotExist("Retry-After"));
        provider.verify();
    }

    @Test
    void omitsInvalidRetryAfterFromProvider() throws Exception {
        provider.expect(requestTo("https://aviationweather.gov/api/data/airport?ids=KMCI&format=json"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", "soon"));

        MvcResult request = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(request))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().doesNotExist("Retry-After"));
        provider.verify();
    }

    @Test
    void exportsOpenCircuitAndRejectedLookup() throws Exception {
        circuitBreaker.transitionToOpenState();
        MvcResult lookup = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();
        mockMvc.perform(asyncDispatch(lookup)).andExpect(status().isServiceUnavailable());

        String metrics = mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertTrue(metrics.lines().anyMatch(line -> line.startsWith("resilience4j_circuitbreaker_state{")
                && line.contains("name=\"aviationWeather\"")
                && line.contains("state=\"open\"")
                && line.matches(".* 1(?:\\.0)?")), "Expected an open Aviation Weather circuit");
        assertTrue(metrics.lines().anyMatch(line -> line.startsWith("resilience4j_circuitbreaker_not_permitted_calls_total{")
                && line.contains("name=\"aviationWeather\"")
                && line.matches(".* 1(?:\\.0)?")), "Expected one rejected Aviation Weather lookup");
        provider.verify();
    }

    @Test
    void exportsProviderFailureAndThrottleMetrics() throws Exception {
        String url = "https://aviationweather.gov/api/data/airport?ids=KMCI&format=json";
        for (int attempt = 0; attempt < 3; attempt++) {
            provider.expect(requestTo(url)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        }
        provider.expect(requestTo(url)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        provider.expect(requestTo(url)).andRespond(withSuccess("""
                [{"icaoId":"KMCI","name":"KANSAS CITY INTL"}]
                """, MediaType.APPLICATION_JSON));
        MvcResult failed = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();
        mockMvc.perform(asyncDispatch(failed)).andExpect(status().isBadGateway());

        MvcResult throttled = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();
        mockMvc.perform(asyncDispatch(throttled)).andExpect(status().isServiceUnavailable());

        MvcResult successful = mockMvc.perform(get("/airports/KMCI"))
                .andExpect(request().asyncStarted())
                .andReturn();
        mockMvc.perform(asyncDispatch(successful)).andExpect(status().isOk());

        String metrics = mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(metrics.lines().anyMatch(line -> line.startsWith("http_client_requests_seconds_count{")
                && line.contains("status=\"500\"")
                && line.contains("client_name=\"aviationweather.gov\"")));
        assertTrue(metrics.lines().anyMatch(line -> line.startsWith("http_client_requests_seconds_count{")
                && line.contains("status=\"429\"")
                && line.contains("client_name=\"aviationweather.gov\"")));
        for (String responseStatus : new String[]{"200", "502", "503"}) {
            assertTrue(metrics.lines().anyMatch(line -> line.startsWith("http_server_requests_seconds_count{")
                    && line.contains("status=\"" + responseStatus + "\"")
                    && line.contains("uri=\"/airports/{icao}\"")));
        }
        assertTrue(metrics.lines().filter(line -> line.startsWith("http_client_requests_seconds_count{")
                || line.startsWith("http_server_requests_seconds_count{")).noneMatch(line -> line.contains("KMCI")));
        provider.verify();
    }
}

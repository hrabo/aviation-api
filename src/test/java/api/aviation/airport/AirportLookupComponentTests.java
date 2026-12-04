package api.aviation.airport;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restclient.test.autoconfigure.AutoConfigureMockRestServiceServer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureMockRestServiceServer
class AirportLookupComponentTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MockRestServiceServer provider;

    @Test
    void returnsAirportDetailsFromProvider() throws Exception {
        provider.expect(requestTo("https://aviationweather.gov/api/data/airport?ids=KMCI&format=json"))
                .andRespond(withSuccess("""
                        [{"icaoId":"KMCI","iataId":"MCI","name":"KANSAS CITY INTL",
                          "lat":"39.2976","lon":"-94.7139"}]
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
}

package com.selassies.table;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Guards against the published spec drifting away from the real behaviour.
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiContractTest {

    private static final String CREATE_RESPONSES = "$.paths['/api/bookings'].post.responses";
    private static final String CONFLICT_SCHEMA =
            "['409'].content['application/json'].schema['$ref']";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void documentsEveryStatusOfTheCreateEndpoint() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(CREATE_RESPONSES + "['201']").exists())
                .andExpect(jsonPath(CREATE_RESPONSES + "['200']").exists())
                .andExpect(jsonPath(CREATE_RESPONSES + "['400']").exists())
                .andExpect(jsonPath(CREATE_RESPONSES + "['404']").exists())
                .andExpect(jsonPath(CREATE_RESPONSES + "['409']").exists())
                .andExpect(jsonPath(CREATE_RESPONSES + "['422']").exists());
    }

    @Test
    void documentsTheErrorShape() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.components.schemas.ApiError.properties.fields").exists())
                .andExpect(jsonPath(CREATE_RESPONSES + CONFLICT_SCHEMA)
                        .value("#/components/schemas/ApiError"));
    }

    @Test
    void documentsTheIdempotencyKeyHeader() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/api/bookings'].post.parameters[0].name")
                        .value("Idempotency-Key"))
                .andExpect(jsonPath("$.paths['/api/bookings'].post.parameters[0].in")
                        .value("header"));
    }

    @Test
    void listsTheAvailabilityQueryParameters() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/api/availability'].get.parameters[*].name",
                        hasItems("date", "time", "partySize")));
    }

    @Test
    void stillDescribesTheExistingEndpoints() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/api/reservations'].post").exists())
                .andExpect(jsonPath("$.paths['/api/tables/{id}'].put").exists());
    }
}

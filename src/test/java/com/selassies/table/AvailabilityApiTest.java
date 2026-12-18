package com.selassies.table;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AvailabilityApiTest {

    private static final String DATE = "2099-06-01";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void listsOnlyTablesThatSeatTheParty() throws Exception {
        mockMvc.perform(get("/api/availability")
                        .param("date", DATE).param("time", "19:00").param("partySize", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].label", contains("T2", "T3", "T4")));
    }

    @Test
    void leavesOutATableBookedForAnOverlappingTime() throws Exception {
        mockMvc.perform(post("/api/bookings")
                .header("Idempotency-Key", "availability-test")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"tableId":3,"date":"2099-06-01","time":"19:30","partySize":4,
                         "guestName":"Kwame Asante","phone":"0241112233"}
                        """));
        mockMvc.perform(get("/api/availability")
                        .param("date", DATE).param("time", "20:00").param("partySize", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].label", contains("T2", "T4")));
    }

    @Test
    void rejectsMissingParametersWithFieldDetail() throws Exception {
        mockMvc.perform(get("/api/availability"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists())
                .andExpect(jsonPath("$.fields.time").exists())
                .andExpect(jsonPath("$.fields.partySize").exists());
    }

    @Test
    void rejectsAPartySizeBelowOne() throws Exception {
        mockMvc.perform(get("/api/availability")
                        .param("date", DATE).param("time", "19:00").param("partySize", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.partySize").exists());
    }

    @Test
    void rejectsATimeThatIsNotHoursAndMinutes() throws Exception {
        mockMvc.perform(get("/api/availability")
                        .param("date", DATE).param("time", "evening").param("partySize", "2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.time").value("has an invalid value"));
    }
}

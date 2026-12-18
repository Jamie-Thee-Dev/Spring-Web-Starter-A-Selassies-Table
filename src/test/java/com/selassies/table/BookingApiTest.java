package com.selassies.table;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingApiTest {

    private static final String KEY = "3f6c1d2e-booking-attempt-1";
    private static final String OTHER_KEY = "9a8b7c6d-booking-attempt-2";

    // Table 3 seats four. The date is far ahead so the "no past dates" rule never trips.
    private static final String BODY = """
            {"tableId":3,"date":"2099-06-01","time":"19:30","partySize":3,
             "guestName":"Yaa Boateng","phone":"0209988776"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void createsABookingAndPointsToIt() throws Exception {
        book(KEY, BODY)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/bookings/1")))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.idempotencyKey").doesNotExist());
    }

    @Test
    void getsABooking() throws Exception {
        book(KEY, BODY);
        mockMvc.perform(get("/api/bookings/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guestName").value("Yaa Boateng"));
    }

    @Test
    void retryWithTheSameKeyReturnsTheOriginalBooking() throws Exception {
        book(KEY, BODY);
        book(KEY, BODY)
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(header().string("Location", endsWith("/api/bookings/1")))
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void retryWithTheSameKeyStoresNothingNew() throws Exception {
        book(KEY, BODY);
        book(KEY, BODY);
        mockMvc.perform(get("/api/bookings/2")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/bookings/1/history"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void rejectsTheSameKeyWithADifferentBody() throws Exception {
        book(KEY, BODY);
        book(KEY, BODY.replace("\"partySize\":3", "\"partySize\":4"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value(422));
    }

    @Test
    void rejectsAnOverlappingBookingForTheSameTable() throws Exception {
        book(KEY, BODY);
        book(OTHER_KEY, BODY.replace("19:30", "20:30"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void acceptsABookingTwoHoursLaterOnTheSameTable() throws Exception {
        book(KEY, BODY);
        book(OTHER_KEY, BODY.replace("19:30", "21:30")).andExpect(status().isCreated());
    }

    @Test
    void rejectsASlotHeldByTheOldReservationsEndpoint() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isCreated());
        book(KEY, BODY).andExpect(status().isConflict());
    }

    @Test
    void returnsNotFoundForAnUnknownTable() throws Exception {
        book(KEY, BODY.replace("\"tableId\":3", "\"tableId\":99"))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsAPartyLargerThanTheTable() throws Exception {
        book(KEY, BODY.replace("\"tableId\":3", "\"tableId\":1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.partySize").exists());
    }

    @Test
    void rejectsAMissingIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").value("is required"));
    }

    @Test
    void rejectsABlankIdempotencyKey() throws Exception {
        book("  ", BODY)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());
    }

    @Test
    void rejectsAnInvalidBodyWithFieldDetail() throws Exception {
        book(KEY, "{\"tableId\":3,\"partySize\":0,\"guestName\":\"\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists())
                .andExpect(jsonPath("$.fields.time").exists())
                .andExpect(jsonPath("$.fields.partySize").exists())
                .andExpect(jsonPath("$.fields.guestName").exists());
    }

    @Test
    void rejectsADateInThePast() throws Exception {
        book(KEY, BODY.replace("2099-06-01", "2020-01-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists());
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        book(KEY, "{\"tableId\":")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void cancellingKeepsTheBookingWithStatusCancelled() throws Exception {
        book(KEY, BODY);
        cancel(1).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(get("/api/bookings/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void historyListsCreationThenCancellation() throws Exception {
        book(KEY, BODY);
        cancel(1);
        mockMvc.perform(get("/api/bookings/1/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].type").value("CREATED"))
                .andExpect(jsonPath("$[1].type").value("CANCELLED"))
                .andExpect(jsonPath("$[1].occurredAt").exists());
    }

    @Test
    void cancellingTwiceAddsNoSecondEvent() throws Exception {
        book(KEY, BODY);
        cancel(1);
        cancel(1).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(get("/api/bookings/1/history")).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void cancellingFreesTheSlotForSomeoneElse() throws Exception {
        book(KEY, BODY);
        cancel(1);
        book(OTHER_KEY, BODY).andExpect(status().isCreated());
    }

    @Test
    void returnsNotFoundWhenGettingAnUnknownBooking() throws Exception {
        mockMvc.perform(get("/api/bookings/42")).andExpect(status().isNotFound());
    }

    @Test
    void returnsNotFoundWhenCancellingAnUnknownBooking() throws Exception {
        cancel(42).andExpect(status().isNotFound());
    }

    @Test
    void returnsNotFoundForTheHistoryOfAnUnknownBooking() throws Exception {
        mockMvc.perform(get("/api/bookings/42/history")).andExpect(status().isNotFound());
    }

    @Test
    void rejectsANonNumericBookingId() throws Exception {
        mockMvc.perform(get("/api/bookings/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.id").exists());
    }

    private ResultActions book(String idempotencyKey, String body) throws Exception {
        return mockMvc.perform(post("/api/bookings")
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions cancel(long bookingId) throws Exception {
        return mockMvc.perform(post("/api/bookings/{id}/cancellation", bookingId));
    }
}

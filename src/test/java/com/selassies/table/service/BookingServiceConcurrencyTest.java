package com.selassies.table.service;

import com.selassies.table.dto.BookingRequest;
import com.selassies.table.exception.SlotTakenException;
import com.selassies.table.repository.BookingHistoryRepository;
import com.selassies.table.repository.BookingRepository;
import com.selassies.table.repository.DiningTableRepository;
import com.selassies.table.repository.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Simulates an app that times out and fires the same request again while the first copy is
 * still being processed. Uses the real in-memory repositories, without Spring.
 */
class BookingServiceConcurrencyTest {

    private static final int CONCURRENT_CALLS = 20;
    private static final BookingRequest REQUEST = new BookingRequest(3L, LocalDate.of(2099, 6, 1),
            LocalTime.of(19, 30), 3, "Yaa Boateng", "0209988776");

    private BookingService service;
    private BookingHistoryRepository history;

    @BeforeEach
    void setUp() {
        BookingRepository bookings = new BookingRepository();
        history = new BookingHistoryRepository();
        TableAvailabilityService availability = new TableAvailabilityService(
                new DiningTableRepository(), bookings, new ReservationRepository());
        service = new BookingService(bookings, history, availability);
    }

    @Test
    void simultaneousCopiesOfOneRequestCreateOneBooking() throws Exception {
        List<Future<BookingResult>> outcomes = runAtOnce(() -> service.create("same-key", REQUEST));

        List<BookingResult> results = new ArrayList<>();
        for (Future<BookingResult> outcome : outcomes) {
            results.add(outcome.get());
        }
        long created = results.stream().filter(result -> !result.replayed()).count();
        assertAll(
                () -> assertEquals(1, created),
                () -> assertTrue(results.stream().allMatch(result -> result.booking().id() == 1L)),
                () -> assertEquals(1, history.findByBookingId(1L).size()));
    }

    @Test
    void simultaneousRequestsWithDifferentKeysForOneSlotLetOnlyOneThrough() throws Exception {
        List<Future<BookingResult>> outcomes = runAtOnce(
                () -> service.create(Thread.currentThread().getName(), REQUEST));

        int succeeded = 0;
        for (Future<BookingResult> outcome : outcomes) {
            try {
                outcome.get();
                succeeded++;
            } catch (ExecutionException e) {
                assertInstanceOf(SlotTakenException.class, e.getCause());
            }
        }
        assertEquals(1, succeeded);
    }

    // Starts every call together behind a latch so they really race each other.
    private List<Future<BookingResult>> runAtOnce(Callable<BookingResult> call)
            throws InterruptedException {
        CountDownLatch startSignal = new CountDownLatch(1);
        List<Future<BookingResult>> outcomes = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(CONCURRENT_CALLS)) {
            for (int i = 0; i < CONCURRENT_CALLS; i++) {
                outcomes.add(executor.submit(() -> {
                    startSignal.await();
                    return call.call();
                }));
            }
            startSignal.countDown();
        }
        return outcomes;
    }
}

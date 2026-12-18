package com.selassies.table.repository;

import com.selassies.table.model.BookingEvent;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Append-only log of booking events. Events are never changed or removed. */
@Repository
public class BookingHistoryRepository {

    private final List<BookingEvent> events = new CopyOnWriteArrayList<>();

    public void append(BookingEvent event) {
        events.add(event);
    }

    public List<BookingEvent> findByBookingId(Long bookingId) {
        return events.stream()
                .filter(event -> event.bookingId().equals(bookingId))
                .toList();
    }
}

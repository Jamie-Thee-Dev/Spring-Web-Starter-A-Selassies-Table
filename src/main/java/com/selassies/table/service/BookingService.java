package com.selassies.table.service;

import com.selassies.table.dto.BookingEventResponse;
import com.selassies.table.dto.BookingRequest;
import com.selassies.table.dto.BookingResponse;
import com.selassies.table.exception.IdempotencyKeyReusedException;
import com.selassies.table.exception.NotFoundException;
import com.selassies.table.model.Booking;
import com.selassies.table.model.BookingEvent;
import com.selassies.table.model.BookingEventType;
import com.selassies.table.model.BookingStatus;
import com.selassies.table.model.Slot;
import com.selassies.table.repository.BookingHistoryRepository;
import com.selassies.table.repository.BookingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    private final BookingRepository bookings;
    private final BookingHistoryRepository history;
    private final TableAvailabilityService availability;

    public BookingService(BookingRepository bookings, BookingHistoryRepository history,
                          TableAvailabilityService availability) {
        this.bookings = bookings;
        this.history = history;
        this.availability = availability;
    }

    /**
     * Creates a booking, or replays the earlier result when the same idempotency key comes back.
     * Synchronized so that two copies of one request arriving together cannot both pass the
     * key and slot checks before either is saved.
     */
    public synchronized BookingResult create(String idempotencyKey, BookingRequest request) {
        Optional<Booking> earlier = bookings.findByIdempotencyKey(idempotencyKey);
        if (earlier.isPresent()) {
            return replay(earlier.get(), request);
        }
        availability.requireTableThatSeats(request.tableId(), request.partySize());
        availability.requireFreeSlot(request.tableId(), new Slot(request.date(), request.time()));
        Booking saved = bookings.save(newBooking(idempotencyKey, request));
        recordEvent(saved, BookingEventType.CREATED);
        log.info("Created booking {} for table {}", saved.id(), saved.tableId());
        return new BookingResult(toResponse(saved), false);
    }

    public BookingResponse get(Long id) {
        return toResponse(find(id));
    }

    /** Cancels a booking. Cancelling one that is already cancelled changes nothing. */
    public synchronized BookingResponse cancel(Long id) {
        Booking booking = find(id);
        if (booking.status() == BookingStatus.CANCELLED) {
            return toResponse(booking);
        }
        Booking cancelled = bookings.save(booking.cancelled());
        recordEvent(cancelled, BookingEventType.CANCELLED);
        log.info("Cancelled booking {}", id);
        return toResponse(cancelled);
    }

    public List<BookingEventResponse> history(Long id) {
        find(id);
        return history.findByBookingId(id).stream()
                .map(event -> new BookingEventResponse(event.type(), event.occurredAt()))
                .toList();
    }

    private BookingResult replay(Booking earlier, BookingRequest request) {
        if (!toRequest(earlier).equals(request)) {
            throw new IdempotencyKeyReusedException(
                    "This Idempotency-Key was already used for a different booking request");
        }
        log.info("Replayed booking {} for a repeated Idempotency-Key", earlier.id());
        return new BookingResult(toResponse(earlier), true);
    }

    private Booking find(Long id) {
        return bookings.findById(id)
                .orElseThrow(() -> new NotFoundException("Booking " + id + " not found"));
    }

    private void recordEvent(Booking booking, BookingEventType type) {
        history.append(new BookingEvent(booking.id(), type, Instant.now()));
    }

    private static Booking newBooking(String idempotencyKey, BookingRequest request) {
        return new Booking(null, idempotencyKey, request.tableId(), request.date(), request.time(),
                request.partySize(), request.guestName(), request.phone(), BookingStatus.CONFIRMED);
    }

    private static BookingRequest toRequest(Booking booking) {
        return new BookingRequest(booking.tableId(), booking.date(), booking.time(),
                booking.partySize(), booking.guestName(), booking.phone());
    }

    private static BookingResponse toResponse(Booking booking) {
        return new BookingResponse(booking.id(), booking.tableId(), booking.date(), booking.time(),
                booking.partySize(), booking.guestName(), booking.phone(), booking.status());
    }
}

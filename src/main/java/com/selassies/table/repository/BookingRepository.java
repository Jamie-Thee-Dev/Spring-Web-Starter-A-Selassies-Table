package com.selassies.table.repository;

import com.selassies.table.model.Booking;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Repository
public class BookingRepository {

    private final Map<Long, Booking> store = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    public Optional<Booking> findById(Long id) {
        return Optional.ofNullable(store.get(id));
    }

    public Optional<Booking> findByIdempotencyKey(String idempotencyKey) {
        return store.values().stream()
                .filter(booking -> booking.idempotencyKey().equals(idempotencyKey))
                .findFirst();
    }

    public List<Booking> findByDate(LocalDate date) {
        return store.values().stream()
                .filter(booking -> booking.date().equals(date))
                .toList();
    }

    public Booking save(Booking booking) {
        Booking saved = booking.id() != null ? booking : booking.withId(sequence.incrementAndGet());
        store.put(saved.id(), saved);
        return saved;
    }
}

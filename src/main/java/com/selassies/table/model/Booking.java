package com.selassies.table.model;

import java.time.LocalDate;
import java.time.LocalTime;

public record Booking(
        Long id,
        String idempotencyKey,
        Long tableId,
        LocalDate date,
        LocalTime time,
        int partySize,
        String guestName,
        String phone,
        BookingStatus status) {

    public Slot slot() {
        return new Slot(date, time);
    }

    public boolean holdsTable() {
        return status.holdsTable();
    }

    public Booking withId(Long newId) {
        return new Booking(newId, idempotencyKey, tableId, date, time, partySize, guestName, phone,
                status);
    }

    public Booking cancelled() {
        return new Booking(id, idempotencyKey, tableId, date, time, partySize, guestName, phone,
                BookingStatus.CANCELLED);
    }
}

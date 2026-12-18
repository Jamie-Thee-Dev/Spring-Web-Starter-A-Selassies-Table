package com.selassies.table.model;

import java.time.Instant;

public record BookingEvent(Long bookingId, BookingEventType type, Instant occurredAt) {
}

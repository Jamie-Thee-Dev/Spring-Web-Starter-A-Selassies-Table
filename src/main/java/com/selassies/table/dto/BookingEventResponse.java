package com.selassies.table.dto;

import com.selassies.table.model.BookingEventType;

import java.time.Instant;

public record BookingEventResponse(BookingEventType type, Instant occurredAt) {
}

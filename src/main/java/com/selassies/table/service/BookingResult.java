package com.selassies.table.service;

import com.selassies.table.dto.BookingResponse;

/** The outcome of a create call: the booking, and whether it was a replay of an earlier call. */
public record BookingResult(BookingResponse booking, boolean replayed) {
}

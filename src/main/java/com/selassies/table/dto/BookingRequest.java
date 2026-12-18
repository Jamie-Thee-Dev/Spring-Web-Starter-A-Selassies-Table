package com.selassies.table.dto;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;

public record BookingRequest(
        @NotNull Long tableId,
        @NotNull @FutureOrPresent LocalDate date,
        @NotNull LocalTime time,
        @Min(1) int partySize,
        @NotBlank String guestName,
        @NotBlank String phone) {
}

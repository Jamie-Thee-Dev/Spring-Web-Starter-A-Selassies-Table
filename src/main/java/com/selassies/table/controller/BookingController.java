package com.selassies.table.controller;

import com.selassies.table.dto.BookingEventResponse;
import com.selassies.table.dto.BookingRequest;
import com.selassies.table.dto.BookingResponse;
import com.selassies.table.service.BookingResult;
import com.selassies.table.service.BookingService;
import com.selassies.table.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping(value = "/api/bookings", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Bookings", description = "Retry-safe table bookings with a kept history")
public class BookingController {

    static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    static final String REPLAYED_HEADER = "Idempotent-Replayed";
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;

    private final BookingService service;

    public BookingController(BookingService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(operationId = "createBooking", summary = "Book a table",
            description = "Send the same Idempotency-Key on every retry of one booking attempt. "
                    + "A repeat with the same key and body returns the original booking.")
    @ApiResponse(responseCode = "201", description = "Booking created",
            headers = @Header(name = "Location", description = "URI of the new booking"))
    @ApiResponse(responseCode = "200",
            description = "Replay of an earlier request; nothing new stored",
            headers = @Header(name = REPLAYED_HEADER, description = "Always true on a replay"))
    @ApiResponse(responseCode = "400",
            description = "Invalid body, missing key, or party too large",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Table not found",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "409", description = "Table already booked for an overlapping time",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "422", description = "Idempotency-Key reused with a different body",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public ResponseEntity<BookingResponse> create(
            @Parameter(description = "Client-generated unique value, for example a UUID")
            @RequestHeader(IDEMPOTENCY_KEY_HEADER) @NotBlank @Size(max = MAX_IDEMPOTENCY_KEY_LENGTH)
            String idempotencyKey,
            @Valid @RequestBody BookingRequest request) {
        BookingResult result = service.create(idempotencyKey, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(result.booking().id()).toUri();
        if (result.replayed()) {
            return ResponseEntity.ok()
                    .location(location)
                    .header(REPLAYED_HEADER, "true")
                    .body(result.booking());
        }
        return ResponseEntity.created(location).body(result.booking());
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getBooking", summary = "Fetch one booking")
    @ApiResponse(responseCode = "200", description = "The booking")
    @ApiResponse(responseCode = "404", description = "Booking not found",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public BookingResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping("/{id}/cancellation")
    @Operation(operationId = "cancelBooking", summary = "Cancel a booking",
            description = "The booking is kept with status CANCELLED. Cancelling twice is safe.")
    @ApiResponse(responseCode = "200", description = "The cancelled booking")
    @ApiResponse(responseCode = "404", description = "Booking not found",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public BookingResponse cancel(@PathVariable Long id) {
        return service.cancel(id);
    }

    @GetMapping("/{id}/history")
    @Operation(operationId = "getBookingHistory",
            summary = "List everything that happened to a booking, oldest first")
    @ApiResponse(responseCode = "200", description = "The booking's events")
    @ApiResponse(responseCode = "404", description = "Booking not found",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public List<BookingEventResponse> history(@PathVariable Long id) {
        return service.history(id);
    }
}

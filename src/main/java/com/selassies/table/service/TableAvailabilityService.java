package com.selassies.table.service;

import com.selassies.table.dto.AvailabilityQuery;
import com.selassies.table.dto.TableResponse;
import com.selassies.table.exception.NotFoundException;
import com.selassies.table.exception.PartyTooLargeException;
import com.selassies.table.exception.SlotTakenException;
import com.selassies.table.model.Booking;
import com.selassies.table.model.DiningTable;
import com.selassies.table.model.Slot;
import com.selassies.table.repository.BookingRepository;
import com.selassies.table.repository.DiningTableRepository;
import com.selassies.table.repository.ReservationRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Decides whether a table can take a party at a given slot. Bookings and reservations made
 * through the older reservations endpoint both hold tables, so both are checked.
 */
@Service
public class TableAvailabilityService {

    private final DiningTableRepository tables;
    private final BookingRepository bookings;
    private final ReservationRepository reservations;

    public TableAvailabilityService(DiningTableRepository tables, BookingRepository bookings,
                                    ReservationRepository reservations) {
        this.tables = tables;
        this.bookings = bookings;
        this.reservations = reservations;
    }

    public List<TableResponse> findFreeTables(AvailabilityQuery query) {
        Slot slot = new Slot(query.date(), query.time());
        return tables.findAll().stream()
                .filter(table -> table.getSeats() >= query.partySize())
                .filter(table -> isFree(table.getId(), slot))
                .map(TableService::toResponse)
                .toList();
    }

    public void requireTableThatSeats(Long tableId, int partySize) {
        DiningTable table = tables.findById(tableId)
                .orElseThrow(() -> new NotFoundException("Table " + tableId + " not found"));
        if (partySize > table.getSeats()) {
            throw new PartyTooLargeException("Table " + table.getLabel() + " seats "
                    + table.getSeats() + ", which is too small for a party of " + partySize);
        }
    }

    public void requireFreeSlot(Long tableId, Slot slot) {
        if (!isFree(tableId, slot)) {
            throw new SlotTakenException("Table " + tableId
                    + " is already booked within two hours of " + slot.startTime()
                    + " on " + slot.date());
        }
    }

    private boolean isFree(Long tableId, Slot slot) {
        return !heldByBooking(tableId, slot) && !heldByReservation(tableId, slot);
    }

    private boolean heldByBooking(Long tableId, Slot slot) {
        return bookings.findByDate(slot.date()).stream()
                .filter(Booking::holdsTable)
                .filter(booking -> booking.tableId().equals(tableId))
                .anyMatch(booking -> booking.slot().overlaps(slot));
    }

    private boolean heldByReservation(Long tableId, Slot slot) {
        return reservations.findByDate(slot.date()).stream()
                .filter(reservation -> reservation.getTableId().equals(tableId))
                .anyMatch(reservation -> new Slot(reservation.getDate(), reservation.getTime())
                        .overlaps(slot));
    }
}

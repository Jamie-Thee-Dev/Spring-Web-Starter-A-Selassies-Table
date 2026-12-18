package com.selassies.table.model;

public enum BookingStatus {
    CONFIRMED(true),
    CANCELLED(false);

    private final boolean holdsTable;

    BookingStatus(boolean holdsTable) {
        this.holdsTable = holdsTable;
    }

    /** Whether a booking in this status keeps the table from being booked by someone else. */
    public boolean holdsTable() {
        return holdsTable;
    }
}

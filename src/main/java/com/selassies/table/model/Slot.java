package com.selassies.table.model;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;

public record Slot(LocalDate date, LocalTime startTime) {

    // The restaurant gives each party the table for one two-hour sitting.
    private static final Duration SITTING_LENGTH = Duration.ofHours(2);

    /** Two slots clash when they are on the same date and start less than one sitting apart. */
    public boolean overlaps(Slot other) {
        Duration gap = Duration.between(startTime, other.startTime).abs();
        return date.equals(other.date) && gap.compareTo(SITTING_LENGTH) < 0;
    }
}

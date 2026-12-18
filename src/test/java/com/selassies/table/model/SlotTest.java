package com.selassies.table.model;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlotTest {

    private static final LocalDate DAY = LocalDate.of(2099, 6, 1);
    private static final Slot SEVEN_PM = new Slot(DAY, LocalTime.of(19, 0));

    @Test
    void overlapsWhenStartsAreLessThanTwoHoursApart() {
        assertTrue(SEVEN_PM.overlaps(new Slot(DAY, LocalTime.of(20, 59))));
    }

    @Test
    void overlapsWhenTheOtherSlotStartsEarlier() {
        assertTrue(SEVEN_PM.overlaps(new Slot(DAY, LocalTime.of(17, 30))));
    }

    @Test
    void doesNotOverlapWhenStartsAreExactlyTwoHoursApart() {
        assertFalse(SEVEN_PM.overlaps(new Slot(DAY, LocalTime.of(21, 0))));
    }

    @Test
    void doesNotOverlapOnADifferentDate() {
        assertFalse(SEVEN_PM.overlaps(new Slot(DAY.plusDays(1), LocalTime.of(19, 0))));
    }
}

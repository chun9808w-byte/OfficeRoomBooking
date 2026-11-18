package com.example.officeroombooking;

import org.junit.Test;

import java.util.Calendar;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BookingOverlapTest {
    @Test
    public void overlappingTimeIsDetectedForTheSameRoomAndDate() {
        Booking booking = bookingWithStatus(Booking.Status.CONFIRMED);

        assertTrue(booking.overlaps("Meeting Room 2", date(18, 8), 14 * 60 + 30, 15 * 60 + 30));
        assertFalse(booking.overlaps("Meeting Room 1", date(18, 13), 14 * 60, 15 * 60));
        assertFalse(booking.overlaps("Meeting Room 2", date(19, 13), 14 * 60, 15 * 60));
    }

    @Test
    public void backToBackTimeSlotsDoNotOverlap() {
        Booking booking = bookingWithStatus(Booking.Status.CONFIRMED);

        assertFalse(booking.overlaps("Meeting Room 2", date(18, 8), 13 * 60, 14 * 60));
        assertFalse(booking.overlaps("Meeting Room 2", date(18, 8), 15 * 60, 16 * 60));
    }

    @Test
    public void cancellationPendingStillReservesTheRoom() {
        assertTrue(bookingWithStatus(Booking.Status.CONFIRMED).reservesRoom());
        assertTrue(bookingWithStatus(Booking.Status.CANCELLATION_PENDING).reservesRoom());
        assertFalse(bookingWithStatus(Booking.Status.PENDING).reservesRoom());
        assertFalse(bookingWithStatus(Booking.Status.WITHDRAWN).reservesRoom());
    }

    private static Booking bookingWithStatus(Booking.Status status) {
        return new Booking("booking", "Meeting Room 2", "Team meeting", date(18, 11),
                14 * 60, 15 * 60, 4, status);
    }

    private static long date(int day, int hour) {
        Calendar date = Calendar.getInstance();
        date.clear();
        date.set(2026, Calendar.NOVEMBER, day, hour, 0);
        return date.getTimeInMillis();
    }
}

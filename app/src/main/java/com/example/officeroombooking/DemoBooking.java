package com.example.officeroombooking;

import android.content.Context;

import java.util.Calendar;

final class DemoBooking {
    static final String ID = "employee-demo-confirmed-booking-v1";

    private DemoBooking() { }

    static void seed(Context context, BookingStore store) {
        Calendar tomorrow = Calendar.getInstance();
        tomorrow.add(Calendar.DATE, 1);
        store.ensureDemoBooking(new Booking(ID, "Meeting Room 2",
                context.getString(R.string.demo_booking_title), tomorrow.getTimeInMillis(),
                14 * 60, 15 * 60, 4, Booking.Status.CONFIRMED));
    }
}

package com.example.officeroombooking;

import android.content.res.ColorStateList;
import android.database.sqlite.SQLiteException;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import java.util.List;
import java.util.concurrent.Executor;

public class ManagerReservationsActivity extends AppCompatActivity {
    private static final String TAG = "ManagerReservations";

    private EmployeeSession session;
    private SQLiteBookingStore store;
    private Executor bookingExecutor;
    private LinearLayout reservationList;
    private TextView feedback;
    private MaterialButton retry;
    private int loadVersion;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        session = new EmployeeSession(this);
        if (!session.isManagerSignedIn()) {
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_manager_reservations);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.managerReservationsPage), (view, insets) -> {
            Insets padding = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            return insets;
        });
        MaterialToolbar toolbar = findViewById(R.id.managerReservationsToolbar);
        toolbar.setNavigationOnClickListener(view -> finish());

        BookingApplication app = (BookingApplication) getApplication();
        store = new SQLiteBookingStore(app.getDatabaseHelper(), RoomSelection.officeTimeZone());
        bookingExecutor = app.getBookingExecutor();
        reservationList = findViewById(R.id.managerReservationList);
        feedback = findViewById(R.id.managerReservationsFeedback);
        retry = findViewById(R.id.btnManagerReservationsRetry);
        retry.setOnClickListener(view -> loadReservations());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (reservationList != null) {
            loadReservations();
        }
    }

    @Override
    protected void onPause() {
        loadVersion++;
        super.onPause();
    }

    private void loadReservations() {
        if (!session.isManagerSignedIn()) {
            finish();
            return;
        }
        int version = ++loadVersion;
        reservationList.removeAllViews();
        retry.setVisibility(View.GONE);
        feedback.setText(R.string.manager_reservations_loading);

        bookingExecutor.execute(() -> {
            try {
                List<Booking> bookings = store.listReservationsForManager(session);
                runOnUiThread(() -> {
                    if (canShowResult(version)) {
                        renderReservations(bookings);
                    }
                });
            } catch (SecurityException denied) {
                runOnUiThread(() -> {
                    if (version == loadVersion) {
                        finish();
                    }
                });
            } catch (SQLiteException error) {
                Log.w(TAG, "Could not load reservations", error);
                runOnUiThread(() -> {
                    if (canShowResult(version)) {
                        feedback.setText(R.string.manager_reservations_load_error);
                        retry.setVisibility(View.VISIBLE);
                    }
                });
            }
        });
    }

    private boolean canShowResult(int version) {
        if (version != loadVersion || isFinishing() || isDestroyed()) {
            return false;
        }
        if (!session.isManagerSignedIn()) {
            finish();
            return false;
        }
        return true;
    }

    private void renderReservations(List<Booking> bookings) {
        if (bookings.isEmpty()) {
            feedback.setText(R.string.manager_reservations_empty);
            return;
        }
        feedback.setText(getResources().getQuantityString(
                R.plurals.manager_reservations_count, bookings.size(), bookings.size()));

        for (Booking booking : bookings) {
            View card = getLayoutInflater().inflate(R.layout.item_booking, reservationList, false);
            ((TextView) card.findViewById(R.id.bookingCardTitle)).setText(booking.title);
            ((TextView) card.findViewById(R.id.bookingCardRoom)).setText(booking.roomName);
            TextView status = card.findViewById(R.id.bookingCardStatus);
            if (booking.status == Booking.Status.CONFIRMED) {
                status.setText(R.string.booking_confirmed);
                status.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.booking_confirmed_background)));
                status.setTextColor(getColor(R.color.booking_confirmed_text));
            } else {
                status.setText(R.string.cancellation_pending);
            }
            String time = getString(R.string.room_time_range,
                    RoomSelection.formatTime(booking.startMinutes), RoomSelection.formatTime(booking.endMinutes));
            ((TextView) card.findViewById(R.id.bookingCardPeriod)).setText(getString(
                    R.string.booking_card_metadata, RoomSelection.formatDate(booking.dateMillis), time));
            ((TextView) card.findViewById(R.id.bookingCardAttendees)).setText(getResources().getQuantityString(
                    R.plurals.attendee_count, booking.attendees, booking.attendees));
            TextView owner = card.findViewById(R.id.bookingCardReason);
            owner.setText(getString(R.string.manager_reservations_owner, booking.ownerId));
            owner.setVisibility(View.VISIBLE);
            card.findViewById(R.id.btnBookingAction).setVisibility(View.GONE);
            reservationList.addView(card);
        }
    }
}

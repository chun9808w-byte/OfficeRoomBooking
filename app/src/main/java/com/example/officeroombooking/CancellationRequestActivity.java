package com.example.officeroombooking;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;

public class CancellationRequestActivity extends AppCompatActivity {
    private static final String TAG = "CancellationRequest";
    private static final String BOOKING_ID = "bookingId";

    static Intent open(Context context, String bookingId) {
        return new Intent(context, CancellationRequestActivity.class).putExtra(BOOKING_ID, bookingId);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_cancellation_request);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.cancellationPage), (view, insets) -> {
            Insets padding = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            return insets;
        });

        MaterialToolbar toolbar = findViewById(R.id.cancellationToolbar);
        toolbar.setNavigationOnClickListener(view -> finish());
        findViewById(R.id.btnBackToBookings).setOnClickListener(view -> finish());

        BookingStore store = new BookingStore(this);
        Booking booking = findConfirmedBooking(store, getIntent().getStringExtra(BOOKING_ID));
        if (booking == null) {
            showUnavailable();
            return;
        }

        ((TextView) findViewById(R.id.cancellationBookingTitle)).setText(booking.title);
        ((TextView) findViewById(R.id.cancellationRoomName)).setText(booking.roomName);
        String time = getString(R.string.room_time_range,
                RoomSelection.formatTime(booking.startMinutes), RoomSelection.formatTime(booking.endMinutes));
        ((TextView) findViewById(R.id.cancellationPeriod)).setText(getString(
                R.string.booking_card_metadata, RoomSelection.formatDate(booking.dateMillis), time));

        MaterialAutoCompleteTextView reason = findViewById(R.id.cancellationReason);
        reason.setSimpleItems(R.array.cancellation_reasons);
        findViewById(R.id.btnSubmitCancellation).setOnClickListener(view -> {
            String selectedReason = reason.getText().toString();
            if (selectedReason.equals(getString(R.string.cancellation_no_reason))) {
                selectedReason = "";
            }
            submitCancellation(store, booking.id, selectedReason);
        });
    }

    private Booking findConfirmedBooking(BookingStore store, String bookingId) {
        try {
            for (Booking booking : store.getBookings()) {
                if (booking.id.equals(bookingId) && booking.status == Booking.Status.CONFIRMED) {
                    return booking;
                }
            }
        } catch (IllegalStateException error) {
            Log.w(TAG, "Could not load booking for cancellation", error);
        }
        return null;
    }

    private void submitCancellation(BookingStore store, String bookingId, String reason) {
        try {
            if (store.requestCancellation(bookingId, reason) == null) {
                showUnavailable();
                return;
            }
            setResult(RESULT_OK);
            finish();
        } catch (IllegalStateException error) {
            Log.w(TAG, "Could not save cancellation request", error);
            Snackbar.make(findViewById(R.id.cancellationPage),
                    R.string.cancellation_save_error, Snackbar.LENGTH_LONG).show();
        }
    }

    private void showUnavailable() {
        findViewById(R.id.btnSubmitCancellation).setEnabled(false);
        new MaterialAlertDialogBuilder(this)
                .setMessage(R.string.cancellation_unavailable)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> finish())
                .setOnCancelListener(dialog -> finish())
                .show();
    }
}

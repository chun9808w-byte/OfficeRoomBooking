package com.example.officeroombooking;

import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteException;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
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

import java.util.concurrent.Executor;

public class CancellationRequestActivity extends AppCompatActivity {
    private static final String TAG = "CancellationRequest";
    private static final String BOOKING_ID = "bookingId";

    private SQLiteBookingStore store;
    private String ownerId;
    private Executor bookingExecutor;
    private Button submitButton;

    static Intent open(Context context, String bookingId) {
        return new Intent(context, CancellationRequestActivity.class).putExtra(BOOKING_ID, bookingId);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!new EmployeeSession(this).isSignedIn()) {
            EmployeeNavigation.openSignIn(this);
            return;
        }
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

        BookingApplication app = (BookingApplication) getApplication();
        ownerId = app.account.ownerId;
        store = new SQLiteBookingStore(app.getDatabaseHelper(), RoomSelection.officeTimeZone());
        bookingExecutor = app.getBookingExecutor();
        submitButton = findViewById(R.id.btnSubmitCancellation);
        submitButton.setEnabled(false);
        String bookingId = getIntent().getStringExtra(BOOKING_ID);
        if (bookingId == null) {
            showUnavailable();
            return;
        }
        loadBooking(bookingId);
    }

    private void loadBooking(String bookingId) {
        bookingExecutor.execute(() -> {
            try {
                Booking booking = store.findCancellableForOwner(bookingId, ownerId);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    if (booking == null) {
                        showUnavailable();
                    } else {
                        showBooking(booking);
                    }
                });
            } catch (SQLiteException error) {
                Log.w(TAG, "Could not load booking for cancellation", error);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        showUnavailable();
                    }
                });
            }
        });
    }

    private void showBooking(Booking booking) {
        ((TextView) findViewById(R.id.cancellationBookingTitle)).setText(booking.title);
        ((TextView) findViewById(R.id.cancellationRoomName)).setText(booking.roomName);
        String time = getString(R.string.room_time_range,
                RoomSelection.formatTime(booking.startMinutes), RoomSelection.formatTime(booking.endMinutes));
        ((TextView) findViewById(R.id.cancellationPeriod)).setText(getString(
                R.string.booking_card_metadata, RoomSelection.formatDate(booking.dateMillis), time));

        MaterialAutoCompleteTextView reason = findViewById(R.id.cancellationReason);
        reason.setSimpleItems(R.array.cancellation_reasons);
        submitButton.setEnabled(true);
        submitButton.setOnClickListener(view -> {
            String selectedReason = reason.getText().toString();
            if (selectedReason.equals(getString(R.string.cancellation_no_reason))) {
                selectedReason = "";
            }
            submitCancellation(booking.id, selectedReason);
        });
    }

    private void submitCancellation(String bookingId, String reason) {
        submitButton.setEnabled(false);
        bookingExecutor.execute(() -> {
            try {
                boolean updated = store.requestCancellation(bookingId, ownerId, reason);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    if (updated) {
                        setResult(RESULT_OK);
                        finish();
                    } else {
                        showUnavailable();
                    }
                });
            } catch (SQLiteException error) {
                Log.w(TAG, "Could not save cancellation request", error);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        submitButton.setEnabled(true);
                        Snackbar.make(findViewById(R.id.cancellationPage),
                                R.string.cancellation_save_error, Snackbar.LENGTH_LONG).show();
                    }
                });
            }
        });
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

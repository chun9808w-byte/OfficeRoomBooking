package com.example.officeroombooking;

import android.animation.ValueAnimator;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Objects;
import java.util.UUID;

public class BookingRequestActivity extends AppCompatActivity {
    static final int RESULT_SHOW_BOOKINGS = RESULT_FIRST_USER;
    private static final String TAG = "BookingRequest";
    private RoomSelection selection;
    private BookingStore store;
    private String requestId;
    private Booking submitted;
    private NestedScrollView scroll;
    private MaterialToolbar toolbar;
    private TextInputLayout titleField;
    private TextInputLayout attendeesField;
    private TextInputEditText titleInput;
    private TextInputEditText attendeesInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        selection = RoomSelection.fromIntent(getIntent());
        if (selection == null) {
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_booking_request);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.bookingRequestPage), (view, insets) -> {
            Insets padding = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            return insets;
        });

        store = new BookingStore(this);
        requestId = savedInstanceState == null ? null : savedInstanceState.getString("requestId");
        if (requestId == null) {
            requestId = UUID.randomUUID().toString();
        }
        scroll = findViewById(R.id.bookingRequestScroll);
        toolbar = findViewById(R.id.bookingRequestToolbar);
        titleField = findViewById(R.id.bookingTitleField);
        attendeesField = findViewById(R.id.bookingAttendeesField);
        titleInput = findViewById(R.id.bookingTitle);
        attendeesInput = findViewById(R.id.bookingAttendees);

        Room room = selection.room;
        ((ImageView) findViewById(R.id.bookingRoomPhoto)).setImageResource(room.photo);
        ((TextView) findViewById(R.id.bookingRoomName)).setText(room.name);
        ((TextView) findViewById(R.id.bookingDate)).setText(
                RoomSelection.formatDate(selection.dateMillis));
        ((TextView) findViewById(R.id.bookingTime)).setText(selection.formatTimeRange(this));
        attendeesField.setHelperText(getString(R.string.booking_capacity_limit, room.capacity));
        TextView capacityWarning = findViewById(R.id.bookingCapacityWarning);
        capacityWarning.setText(getString(R.string.booking_capacity_warning, room.capacity));
        attendeesInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) { }

            @Override
            public void afterTextChanged(Editable text) {
                int attendees = parseAttendees();
                boolean usesLessThanHalf = attendees > 0 && attendees * 2 < room.capacity;
                capacityWarning.setVisibility(usesLessThanHalf ? View.VISIBLE : View.GONE);
            }
        });
        attendeesInput.setText(String.valueOf(selection.attendees));

        toolbar.setNavigationOnClickListener(view -> closeRequest());
        findViewById(R.id.btnCancelBookingRequest).setOnClickListener(view -> finish());
        findViewById(R.id.btnSubmitBookingRequest).setOnClickListener(view -> submitRequest());
        findViewById(R.id.btnViewMyBookings).setOnClickListener(view -> {
            setResult(RESULT_SHOW_BOOKINGS);
            finish();
        });
        findViewById(R.id.btnReturnToRooms).setOnClickListener(view -> closeRequest());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                closeRequest();
            }
        });
        if (savedInstanceState != null) {
            restoreSubmission();
        }
    }

    private void restoreSubmission() {
        try {
            for (Booking booking : store.getBookings()) {
                if (requestId.equals(booking.id)) {
                    showConfirmation(booking, false);
                    return;
                }
            }
        } catch (IllegalStateException error) {
            Log.w(TAG, "Could not restore the last request", error);
        }
    }

    private void submitRequest() {
        if (submitted != null) {
            return;
        }
        String title = Objects.toString(titleInput.getText(), "").trim();
        int attendees = parseAttendees();
        boolean validAttendees = attendees >= 1 && attendees <= selection.room.capacity;
        titleField.setError(title.isEmpty() ? getString(R.string.booking_title_required) : null);
        attendeesField.setError(validAttendees ? null : getString(
                R.string.booking_attendees_invalid, selection.room.capacity));
        if (title.isEmpty() || !validAttendees) {
            (title.isEmpty() ? titleInput : attendeesInput).requestFocus();
            return;
        }

        Booking request = new Booking(requestId, selection.room.name, title, selection.dateMillis,
                selection.startMinutes, selection.endMinutes, attendees);
        try {
            showConfirmation(store.submit(request), true);
        } catch (BookingStore.ConflictException conflict) {
            showConflict(conflict.roomUnavailable);
        } catch (IllegalStateException error) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.booking_save_error_title)
                    .setMessage(R.string.booking_save_error)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
        }
    }

    private void showConflict(boolean roomUnavailable) {
        String time = getString(R.string.booking_card_metadata,
                RoomSelection.formatDate(selection.dateMillis), selection.formatTimeRange(this));
        int title = roomUnavailable ? R.string.room_conflict_title : R.string.pending_conflict_title;
        int message = roomUnavailable ? R.string.room_conflict_message : R.string.pending_conflict_message;
        int primaryAction = roomUnavailable ? R.string.find_another_room : R.string.view_my_bookings;
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(getString(message, time))
                .setNegativeButton(R.string.back_to_booking_request, null)
                .setPositiveButton(primaryAction, (dialog, which) -> {
                    setResult(roomUnavailable ? RESULT_OK : RESULT_SHOW_BOOKINGS);
                    finish();
                })
                .show();
    }

    private int parseAttendees() {
        try {
            return Integer.parseInt(Objects.toString(attendeesInput.getText(), "").trim());
        } catch (NumberFormatException error) {
            return 0;
        }
    }

    private void showConfirmation(Booking booking, boolean animate) {
        submitted = booking;
        new WindowInsetsControllerCompat(getWindow(), scroll).hide(WindowInsetsCompat.Type.ime());
        toolbar.setTitle(R.string.request_submitted);
        toolbar.setNavigationContentDescription(R.string.back_to_rooms);
        findViewById(R.id.bookingForm).setVisibility(View.GONE);
        findViewById(R.id.bookingConfirmation).setVisibility(View.VISIBLE);
        ((TextView) findViewById(R.id.submittedMeetingTitle)).setText(booking.title);
        ((TextView) findViewById(R.id.submittedAttendees)).setText(getResources().getQuantityString(
                R.plurals.attendee_count, booking.attendees, booking.attendees));
        scroll.post(() -> scroll.scrollTo(0, 0));
        if (animate) {
            animateSavedCheckmark();
        }
    }

    private void animateSavedCheckmark() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !ValueAnimator.areAnimatorsEnabled()) {
            return;
        }
        View checkmark = findViewById(R.id.bookingSavedCheckmark);
        checkmark.setAlpha(0f);
        checkmark.setScaleX(0.8f);
        checkmark.setScaleY(0.8f);
        checkmark.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(240)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private void closeRequest() {
        if (submitted != null) {
            setResult(RESULT_OK);
        }
        finish();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("requestId", requestId);
    }
}

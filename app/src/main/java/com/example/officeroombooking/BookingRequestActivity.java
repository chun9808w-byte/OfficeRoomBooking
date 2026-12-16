package com.example.officeroombooking;

import android.animation.ValueAnimator;
import android.database.sqlite.SQLiteException;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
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
import java.util.concurrent.Executor;

public class BookingRequestActivity extends AppCompatActivity {
    static final int RESULT_SHOW_BOOKINGS = RESULT_FIRST_USER;
    private static final String TAG = "BookingRequest";

    static final String EXTRA_DRAFT_ID = "draftId";
    private SQLiteDraftStore drafts;
    private EmployeeSession session;
    private Button draftButton;
    private TextView draftNotice;
    private boolean editingDraft;
    private RoomSelection selection;
    private SQLiteBookingStore store;
    private String ownerId;
    private Executor bookingExecutor;
    private Button submitButton;
    private boolean storageBusy;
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
        session = new EmployeeSession(this);
        if (!session.isSignedIn()) {
            EmployeeNavigation.openSignIn(this);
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

        BookingApplication app = (BookingApplication) getApplication();
        ownerId = session.ownerId();
        drafts = new SQLiteDraftStore(app.getDatabaseHelper(), session);
        store = new SQLiteBookingStore(app.getDatabaseHelper(), RoomSelection.officeTimeZone());
        bookingExecutor = app.getBookingExecutor();
        requestId = savedInstanceState == null ? getIntent().getStringExtra(EXTRA_DRAFT_ID)
                : savedInstanceState.getString("requestId");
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
        findViewById(R.id.btnCancelBookingRequest).setOnClickListener(view -> closeRequest());
        submitButton = findViewById(R.id.btnSubmitBookingRequest);
        draftButton = findViewById(R.id.btnSaveDraft);
        draftNotice = findViewById(R.id.draftNotice);
        draftButton.setOnClickListener(view -> saveForm(true));
        submitButton.setOnClickListener(view -> saveForm(false));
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
        if (savedInstanceState != null || getIntent().hasExtra(EXTRA_DRAFT_ID)) {
            restoreForm(savedInstanceState == null);
        }
    }

    private void restoreForm(boolean openingDraft) {
        setStorageBusy(true);
        bookingExecutor.execute(() -> {
            try {
                Booking saved = store.findForOwner(requestId, ownerId);
                BookingDraft draft = saved == null ? drafts.find(requestId) : null;
                finishStorageWork(() -> {
                    if (saved != null) {
                        showConfirmation(saved, false);
                    } else if (draft != null) {
                        // Rotation restores any newer, unsaved text from the view state.
                        if (openingDraft) {
                            titleInput.setText(draft.title);
                            attendeesInput.setText(String.valueOf(draft.selection.attendees));
                        }
                        markAsDraft(R.string.draft_private);
                    } else if (getIntent().hasExtra(EXTRA_DRAFT_ID)) {
                        closeWithError(R.string.draft_missing);
                    }
                });
            } catch (SQLiteException | SecurityException | IllegalArgumentException error) {
                Log.w(TAG, "Could not restore the last request", error);
                finishStorageWork(() -> closeWithError(R.string.bookings_load_error));
            }
        });
    }

    private void closeWithError(int message) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show();
        finish();
    }

    private void markAsDraft(int message) {
        editingDraft = true;
        draftButton.setText(R.string.update_draft);
        ((Button) findViewById(R.id.btnCancelBookingRequest)).setText(R.string.close_draft);
        draftNotice.setText(message);
        draftNotice.setVisibility(View.VISIBLE);
    }

    private void saveForm(boolean saveDraft) {
        if (submitted != null || storageBusy || !session.isSignedIn()) {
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

        if (saveDraft) {
            RoomSelection slot = new RoomSelection(selection.room, selection.dateMillis,
                    selection.startMinutes, selection.endMinutes, attendees);
            saveDraft(new BookingDraft(requestId, title, slot));
            return;
        }

        boolean fromDraft = editingDraft;
        Booking request = new Booking(requestId, selection.room.name, title, selection.dateMillis,
                selection.startMinutes, selection.endMinutes, attendees);
        setStorageBusy(true);
        bookingExecutor.execute(() -> {
            try {
                if (!session.isSignedIn()) {
                    finishStorageWork(this::finish);
                    return;
                }
                Booking saved = store.submitPending(request, ownerId, fromDraft);
                finishStorageWork(() -> showConfirmation(saved, true));
            } catch (SQLiteBookingStore.ConflictException conflict) {
                finishStorageWork(() -> showConflict(conflict.roomUnavailable));
            } catch (IllegalArgumentException error) {
                finishStorageWork(() -> new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.invalid_time_title)
                        .setMessage(R.string.booking_future_time_required)
                        .setPositiveButton(android.R.string.ok, null)
                        .show());
            } catch (SQLiteException error) {
                Log.w(TAG, "Could not save booking request", error);
                finishStorageWork(this::showSaveError);
            }
        });
    }

    private void saveDraft(BookingDraft draft) {
        boolean updating = editingDraft;
        setStorageBusy(true);
        bookingExecutor.execute(() -> {
            try {
                drafts.save(draft, updating);
                finishStorageWork(() -> {
                    new WindowInsetsControllerCompat(getWindow(), scroll).hide(WindowInsetsCompat.Type.ime());
                    markAsDraft(updating ? R.string.draft_updated : R.string.draft_saved);
                    scroll.post(() -> scroll.smoothScrollTo(0, scroll.getChildAt(0).getHeight()));
                });
            } catch (SQLiteException | SecurityException error) {
                Log.w(TAG, "Could not save draft", error);
                finishStorageWork(() -> {
                    draftNotice.setText(R.string.draft_save_error);
                    draftNotice.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void setStorageBusy(boolean busy) {
        storageBusy = busy;
        draftButton.setEnabled(!busy);
        titleInput.setEnabled(!busy);
        attendeesInput.setEnabled(!busy);
        submitButton.setEnabled(!busy);
        submitButton.setText(busy ? R.string.booking_working : R.string.submit_booking_request);
    }

    private void finishStorageWork(Runnable onComplete) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            setStorageBusy(false);
            onComplete.run();
        });
    }

    private void showSaveError() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.booking_save_error_title)
                .setMessage(R.string.booking_save_error)
                .setPositiveButton(android.R.string.ok, null)
                .show();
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
        if (storageBusy) {
            return;
        }
        if (submitted != null) {
            setResult(RESULT_OK);
        }
        finish();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("requestId", requestId);
    }
}

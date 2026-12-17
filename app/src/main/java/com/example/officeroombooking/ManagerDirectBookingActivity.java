package com.example.officeroombooking;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.database.sqlite.SQLiteException;
import android.graphics.Rect;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Calendar;
import java.util.UUID;
import java.util.concurrent.Executor;

public class ManagerDirectBookingActivity extends AppCompatActivity {
    private static final String TAG = "ManagerDirectBooking";

    private final Calendar date = Calendar.getInstance(RoomSelection.officeTimeZone());
    private int startMinutes = 9 * 60;
    private int endMinutes = 10 * 60;
    private String bookingId = UUID.randomUUID().toString();
    private String submittedRecipient;
    private EditText employeeUsername;
    private ApiTask lookup;
    private boolean saving;
    private boolean saved;

    private EmployeeSession session;
    private SQLiteBookingStore store;
    private Executor executor;
    private RadioGroup recipient;
    private View room;
    private int roomIndex;
    private EditText title;
    private EditText attendees;
    private Button dateButton;
    private Button startButton;
    private Button endButton;
    private Button submit;
    private TextView feedback;
    private BottomNavigationView navigation;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        session = new EmployeeSession(this);
        if (!session.isManagerSignedIn()) {
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_manager_direct_booking);
        navigation = ManagerNavigation.bind(this, R.id.navManagerNewBooking);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.managerDirectPage), (view, insets) -> {
            Insets padding = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            // A floating keyboard can report itself visible without covering the bottom tabs.
            boolean docked = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                    > insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
            navigation.setVisibility(docked ? View.GONE : View.VISIBLE);
            return WindowInsetsCompat.CONSUMED;
        });

        BookingApplication app = (BookingApplication) getApplication();
        store = new SQLiteBookingStore(app.getDatabaseHelper(), RoomSelection.officeTimeZone());
        executor = app.getBookingExecutor();
        recipient = findViewById(R.id.managerDirectRecipient);
        employeeUsername = findViewById(R.id.managerEmployeeUsername);
        recipient.setOnCheckedChangeListener((group, checked) ->
                findViewById(R.id.employeeUsernameContainer).setVisibility(
                        checked == R.id.managerDirectEmployee ? View.VISIBLE : View.GONE));
        room = findViewById(R.id.managerDirectRoom);
        title = findViewById(R.id.managerDirectTitle);
        attendees = findViewById(R.id.managerDirectAttendees);
        dateButton = findViewById(R.id.managerDirectDate);
        startButton = findViewById(R.id.managerDirectStart);
        endButton = findViewById(R.id.managerDirectEnd);
        submit = findViewById(R.id.managerDirectSubmit);
        feedback = findViewById(R.id.managerDirectFeedback);

        room.setOnClickListener(view -> chooseRoom());
        findViewById(R.id.managerDirectViewBookings).setOnClickListener(view ->
                navigation.setSelectedItemId(R.id.navManagerReservations));
        findViewById(R.id.managerDirectAnother).setOnClickListener(view -> startAnotherBooking());

        date.add(Calendar.DATE, 1);
        if (state == null) {
            applyRoomChoice(getIntent());
        } else {
            roomIndex = state.getInt("roomIndex");
            date.setTimeInMillis(state.getLong("date", date.getTimeInMillis()));
            startMinutes = state.getInt("start", startMinutes);
            endMinutes = state.getInt("end", endMinutes);
            bookingId = state.getString("bookingId", bookingId);
            String previousRecipient = state.getString("submittedRecipient");
            if (previousRecipient != null) {
                submittedRecipient = previousRecipient;
                restoreReceipt();
            }
        }

        updateSlotLabels();
        dateButton.setOnClickListener(view -> chooseDate());
        startButton.setOnClickListener(view -> chooseTime(true));
        endButton.setOnClickListener(view -> chooseTime(false));
        submit.setOnClickListener(view -> save());
        lookup = new androidx.lifecycle.ViewModelProvider(this).get(ApiTask.class);
        if (lookup.busy) setSaving(true);
        lookup.result.observe(this, result -> {
            if (result == null) return;
            lookup.consumed();
            if (!session.isManagerSignedIn()) {
                finish();
            } else if (result.error != 0) {
                showResult(null, result.error);
            } else {
                saveFor(result.account);
            }
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Returning to the tab keeps a draft, but a completed booking gets a fresh form.
        if (saved) {
            startAnotherBooking();
        }
        applyRoomChoice(intent);
        findViewById(R.id.managerDirectPage).requestFocus();
    }

    private void applyRoomChoice(Intent intent) {
        RoomSelection slot = RoomSelection.fromIntent(intent);
        int index = intent.getIntExtra(ManagerNavigation.EXTRA_ROOM_INDEX, -1);
        if (slot != null) {
            for (int i = 0; i < Room.CATALOGUE.length; i++) {
                if (Room.CATALOGUE[i] == slot.room) {
                    index = i;
                    break;
                }
            }
        }
        if (index < 0 || index >= Room.CATALOGUE.length || saving) {
            return;
        }
        roomIndex = index;
        if (slot != null) {
            date.setTimeInMillis(slot.dateMillis);
            startMinutes = slot.startMinutes;
            endMinutes = slot.endMinutes;
        }
        attendees.setError(null);
        updateSlotLabels();
        scrollToSummary();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!session.isManagerSignedIn()) {
            finish();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("roomIndex", roomIndex);
        state.putLong("date", date.getTimeInMillis());
        state.putInt("start", startMinutes);
        state.putInt("end", endMinutes);
        state.putString("bookingId", bookingId);
        if (submittedRecipient != null) {
            state.putString("submittedRecipient", submittedRecipient);
        }
    }

    private void chooseRoom() {
        String[] rooms = new String[Room.CATALOGUE.length];
        for (int i = 0; i < rooms.length; i++) {
            Room item = Room.CATALOGUE[i];
            String capacity = getResources().getQuantityString(
                    R.plurals.attendee_count, item.capacity, item.capacity);
            rooms[i] = getString(R.string.manager_direct_room_capacity, item.name, capacity);
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.manager_direct_room)
                .setSingleChoiceItems(rooms, roomIndex, (dialog, index) -> {
                    roomIndex = index;
                    attendees.setError(null);
                    updateSlotLabels();
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void chooseDate() {
        DatePickerDialog picker = new DatePickerDialog(this, (view, year, month, day) -> {
            date.set(year, month, day, 12, 0, 0);
            updateSlotLabels();
        }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH));
        picker.show();
    }

    private void chooseTime(boolean start) {
        int minutes = start ? startMinutes : endMinutes;
        new TimePickerDialog(this, (view, hour, minute) -> {
            if (start) {
                startMinutes = hour * 60 + minute;
            } else {
                endMinutes = hour * 60 + minute;
            }
            updateSlotLabels();
        }, minutes / 60, minutes % 60, true).show();
    }

    private void updateSlotLabels() {
        Room selected = Room.CATALOGUE[roomIndex];
        String day = RoomSelection.formatDate(date.getTimeInMillis());
        String time = getString(R.string.room_time_range, RoomSelection.formatTime(startMinutes),
                RoomSelection.formatTime(endMinutes));
        ((ImageView) findViewById(R.id.managerDirectPhoto)).setImageResource(selected.photo);
        ((TextView) findViewById(R.id.managerDirectName)).setText(selected.name);
        ((TextView) findViewById(R.id.managerDirectDetails)).setText(
                getString(R.string.manager_direct_details, day, time, selected.capacity));
        feedback.setVisibility(View.GONE);
        dateButton.setText(day);
        startButton.setText(getString(R.string.manager_direct_start, RoomSelection.formatTime(startMinutes)));
        endButton.setText(getString(R.string.manager_direct_end, RoomSelection.formatTime(endMinutes)));
    }

    private void save() {
        if (saving || saved || !session.isManagerSignedIn()) {
            return;
        }
        Room selectedRoom = Room.CATALOGUE[roomIndex];
        String bookingTitle = title.getText().toString().trim();
        if (bookingTitle.isEmpty()) {
            title.setError(getString(R.string.booking_title_required));
            title.requestFocus();
            return;
        }
        int people = attendeeCount();
        if (people < 1 || people > selectedRoom.capacity) {
            attendees.setError(getString(R.string.booking_attendees_invalid, selectedRoom.capacity));
            attendees.requestFocus();
            return;
        }
        BookingApplication app = (BookingApplication) getApplication();
        WindowCompat.getInsetsController(getWindow(), submit).hide(WindowInsetsCompat.Type.ime());
        if (recipient.getCheckedRadioButtonId() == R.id.managerDirectEmployee) {
            String name = employeeUsername.getText().toString().trim();
            if (!Account.validUsername(name)) {
                employeeUsername.setError(getString(R.string.api_username_invalid));
                employeeUsername.requestFocus();
                return;
            }
            setSaving(true);
            AccountDirectory directory = app.currentDirectory();
            feedback.setText(R.string.account_working);
            feedback.setVisibility(View.VISIBLE);
            lookup.start(app, R.id.managerDirectEmployee, () -> directory.employeeForBooking(name));
        } else {
            saveFor(app.account);
        }
    }

    private void saveFor(Account selectedRecipient) {
        RoomSelection selection = new RoomSelection(Room.CATALOGUE[roomIndex], date.getTimeInMillis(),
                startMinutes, endMinutes, attendeeCount());
        String bookingTitle = title.getText().toString().trim();
        submittedRecipient = selectedRecipient.ownerId;
        feedback.setVisibility(View.GONE);
        setSaving(true);
        executor.execute(() -> {
            try {
                showResult(store.createManagerBooking(session, bookingId,
                        selectedRecipient, bookingTitle, selection), 0);
            } catch (SQLiteBookingStore.ConflictException error) {
                showResult(null, R.string.manager_direct_overlap);
            } catch (IllegalArgumentException error) {
                showResult(null, R.string.booking_future_time_required);
            } catch (SecurityException error) {
                runOnUiThread(this::finish);
            } catch (SQLiteException error) {
                Log.e(TAG, "Could not create booking", error);
                showResult(null, R.string.manager_direct_save_failed);
            }
        });
    }

    private int attendeeCount() {
        try {
            return Integer.parseInt(attendees.getText().toString().trim());
        } catch (NumberFormatException error) {
            return 0;
        }
    }

    private void restoreReceipt() {
        setSaving(true);
        executor.execute(() -> {
            try {
                showResult(store.findForOwner(bookingId, submittedRecipient), 0);
            } catch (SQLiteException error) {
                Log.e(TAG, "Could not reload booking", error);
                showResult(null, R.string.manager_direct_save_failed);
            }
        });
    }

    private void showResult(Booking booking, int errorMessage) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (!session.isManagerSignedIn()) {
                finish();
                return;
            }
            saved = booking != null;
            if (saved) {
                String who = session.ownerId().equals(submittedRecipient)
                        ? getString(R.string.manager_direct_for_you)
                        : getString(R.string.manager_direct_for_employee, Account.displayOwner(submittedRecipient));
                String count = getResources().getQuantityString(R.plurals.attendee_count,
                        booking.attendees, booking.attendees);
                ((TextView) findViewById(R.id.managerDirectConfirmation)).setText(
                        getString(R.string.manager_direct_receipt, booking.title, who, count));
                showReceipt(true);
            } else {
                submittedRecipient = null;
                if (errorMessage != 0) {
                    feedback.setText(errorMessage);
                    feedback.setVisibility(View.VISIBLE);
                    feedback.post(() -> feedback.requestRectangleOnScreen(
                            new Rect(0, 0, feedback.getWidth(), feedback.getHeight())));
                }
            }
            setSaving(false);
        });
    }

    private void startAnotherBooking() {
        saved = false;
        submittedRecipient = null;
        bookingId = UUID.randomUUID().toString();
        title.setText("");
        attendees.setText("");
        employeeUsername.setText("");
        recipient.check(R.id.managerDirectSelf);
        showReceipt(false);
        setSaving(false);
    }

    private void showReceipt(boolean visible) {
        MaterialToolbar toolbar = findViewById(R.id.managerDirectToolbar);
        toolbar.setTitle(visible ? R.string.manager_direct_confirmed : R.string.manager_direct_new);
        findViewById(R.id.managerDirectForm).setVisibility(visible ? View.GONE : View.VISIBLE);
        findViewById(R.id.managerDirectChangeRoom).setVisibility(visible ? View.GONE : View.VISIBLE);
        findViewById(R.id.managerDirectReceipt).setVisibility(visible ? View.VISIBLE : View.GONE);
        scrollToSummary();
    }

    private void scrollToSummary() {
        findViewById(R.id.managerDirectPage).requestFocus();
        NestedScrollView scroll = findViewById(R.id.managerDirectScroll);
        scroll.post(() -> scroll.scrollTo(0, 0));
    }

    private void setSaving(boolean busy) {
        saving = busy;
        navigation.getMenu().setGroupEnabled(0, !busy);
        submit.setText(busy ? R.string.manager_direct_checking : R.string.manager_direct_submit);
        View[] inputs = {findViewById(R.id.managerDirectSelf), findViewById(R.id.managerDirectEmployee),
                room, employeeUsername, title, attendees, dateButton, startButton, endButton, submit};
        for (View input : inputs) {
            input.setEnabled(!busy && !saved);
        }
    }
}

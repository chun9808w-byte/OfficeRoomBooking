package com.example.officeroombooking;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.database.sqlite.SQLiteException;
import android.graphics.Rect;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.util.Calendar;
import java.util.UUID;
import java.util.concurrent.Executor;

public class ManagerDirectBookingActivity extends AppCompatActivity {
    private static final String TAG = "ManagerDirectBooking";

    private final Calendar date = Calendar.getInstance(RoomSelection.officeTimeZone());
    private int startMinutes = 9 * 60;
    private int endMinutes = 10 * 60;
    private String bookingId = UUID.randomUUID().toString();
    private SQLiteBookingStore.ManagerRecipient submittedRecipient;
    private boolean saving;
    private boolean saved;

    private EmployeeSession session;
    private SQLiteBookingStore store;
    private Executor executor;
    private Spinner recipient;
    private Spinner room;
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
            navigation.setVisibility(insets.isVisible(WindowInsetsCompat.Type.ime()) ? View.GONE : View.VISIBLE);
            return WindowInsetsCompat.CONSUMED;
        });

        BookingApplication app = (BookingApplication) getApplication();
        store = new SQLiteBookingStore(app.getDatabaseHelper(), RoomSelection.officeTimeZone());
        executor = app.getBookingExecutor();
        recipient = findViewById(R.id.managerDirectRecipient);
        room = findViewById(R.id.managerDirectRoom);
        title = findViewById(R.id.managerDirectTitle);
        attendees = findViewById(R.id.managerDirectAttendees);
        dateButton = findViewById(R.id.managerDirectDate);
        startButton = findViewById(R.id.managerDirectStart);
        endButton = findViewById(R.id.managerDirectEnd);
        submit = findViewById(R.id.managerDirectSubmit);
        feedback = findViewById(R.id.managerDirectFeedback);

        setOptions(recipient, new String[] {getString(R.string.manager_direct_self),
                getString(R.string.manager_direct_employee)});
        String[] rooms = new String[Room.CATALOGUE.length];
        for (int i = 0; i < rooms.length; i++) {
            Room item = Room.CATALOGUE[i];
            rooms[i] = getString(R.string.manager_direct_room_capacity, item.name, item.capacity);
        }
        setOptions(room, rooms);

        date.add(Calendar.DATE, 1);
        if (state != null) {
            date.setTimeInMillis(state.getLong("date", date.getTimeInMillis()));
            startMinutes = state.getInt("start", startMinutes);
            endMinutes = state.getInt("end", endMinutes);
            bookingId = state.getString("bookingId", bookingId);
            String previousRecipient = state.getString("submittedRecipient");
            if (previousRecipient != null) {
                submittedRecipient = SQLiteBookingStore.ManagerRecipient.valueOf(previousRecipient);
                restoreReceipt();
            }
        }

        updateSlotLabels();
        dateButton.setOnClickListener(view -> chooseDate());
        startButton.setOnClickListener(view -> chooseTime(true));
        endButton.setOnClickListener(view -> chooseTime(false));
        submit.setOnClickListener(view -> save());
        MaterialToolbar toolbar = findViewById(R.id.managerDirectToolbar);
        toolbar.setNavigationOnClickListener(view -> finish());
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
        state.putLong("date", date.getTimeInMillis());
        state.putInt("start", startMinutes);
        state.putInt("end", endMinutes);
        state.putString("bookingId", bookingId);
        if (submittedRecipient != null) {
            state.putString("submittedRecipient", submittedRecipient.name());
        }
    }

    private void setOptions(Spinner spinner, String[] options) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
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
        dateButton.setText(RoomSelection.formatDate(date.getTimeInMillis()));
        startButton.setText(getString(R.string.manager_direct_start, RoomSelection.formatTime(startMinutes)));
        endButton.setText(getString(R.string.manager_direct_end, RoomSelection.formatTime(endMinutes)));
    }

    private void save() {
        if (saving || saved || !session.isManagerSignedIn()) {
            return;
        }
        Room selectedRoom = Room.CATALOGUE[room.getSelectedItemPosition()];
        String bookingTitle = title.getText().toString().trim();
        if (bookingTitle.isEmpty()) {
            title.setError(getString(R.string.manager_direct_title_required));
            title.requestFocus();
            return;
        }
        int people = attendeeCount();
        if (people < 1 || people > selectedRoom.capacity) {
            attendees.setError(getString(R.string.manager_direct_attendees_invalid, selectedRoom.capacity));
            attendees.requestFocus();
            return;
        }
        RoomSelection selection = new RoomSelection(selectedRoom, date.getTimeInMillis(),
                startMinutes, endMinutes, people);
        SQLiteBookingStore.ManagerRecipient selectedRecipient = recipient.getSelectedItemPosition() == 0
                ? SQLiteBookingStore.ManagerRecipient.SELF : SQLiteBookingStore.ManagerRecipient.EMPLOYEE;
        WindowCompat.getInsetsController(getWindow(), submit).hide(WindowInsetsCompat.Type.ime());
        submittedRecipient = selectedRecipient;
        feedback.setText(R.string.manager_direct_checking);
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
                showResult(store.findForOwner(bookingId, submittedRecipient.ownerId), 0);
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
                int recipientLabel = submittedRecipient == SQLiteBookingStore.ManagerRecipient.SELF
                        ? R.string.manager_direct_self : R.string.manager_direct_employee;
                feedback.setText(getString(R.string.manager_direct_confirmed, getString(recipientLabel),
                        booking.title, booking.roomName, RoomSelection.formatDate(booking.dateMillis),
                        RoomSelection.formatTime(booking.startMinutes),
                        RoomSelection.formatTime(booking.endMinutes)));
            } else {
                submittedRecipient = null;
                feedback.setText(errorMessage == 0 ? "" : getString(errorMessage));
            }
            setSaving(false);
            if (saved || errorMessage != 0) {
                feedback.post(() -> feedback.requestRectangleOnScreen(
                        new Rect(0, 0, feedback.getWidth(), feedback.getHeight())));
            }
        });
    }

    private void setSaving(boolean busy) {
        saving = busy;
        navigation.getMenu().setGroupEnabled(0, !busy);
        View[] inputs = {recipient, room, title, attendees, dateButton, startButton, endButton, submit};
        for (View input : inputs) {
            input.setEnabled(!busy && !saved);
        }
    }
}

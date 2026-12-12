package com.example.officeroombooking;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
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

import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;

public class ManagerRoomStatusActivity extends AppCompatActivity {
    private static final String TAG = "ManagerRoomStatus";

    private final Calendar date = Calendar.getInstance(RoomSelection.officeTimeZone());
    private final Map<String, TextView> statusLabels = new LinkedHashMap<>();
    private int startMinutes = 9 * 60;
    private int endMinutes = 10 * 60;
    private int loadVersion;
    private EmployeeSession session;
    private SQLiteBookingStore store;
    private Executor bookingExecutor;
    private MaterialButton dateButton;
    private MaterialButton startButton;
    private MaterialButton endButton;
    private MaterialButton checkButton;
    private TextView feedback;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        session = new EmployeeSession(this);
        if (!session.isManagerSignedIn()) {
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_manager_room_status);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.managerRoomStatusPage), (view, insets) -> {
            Insets padding = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        MaterialToolbar toolbar = findViewById(R.id.managerRoomStatusToolbar);
        toolbar.setNavigationOnClickListener(view -> finish());
        ManagerNavigation.bind(this, R.id.navManagerRoomStatus);

        BookingApplication app = (BookingApplication) getApplication();
        store = new SQLiteBookingStore(app.getDatabaseHelper(), RoomSelection.officeTimeZone());
        bookingExecutor = app.getBookingExecutor();
        dateButton = findViewById(R.id.managerRoomStatusDate);
        startButton = findViewById(R.id.managerRoomStatusStart);
        endButton = findViewById(R.id.managerRoomStatusEnd);
        checkButton = findViewById(R.id.managerRoomStatusCheck);
        feedback = findViewById(R.id.managerRoomStatusFeedback);

        LinearLayout rooms = findViewById(R.id.managerRoomStatusList);
        for (Room room : Room.CATALOGUE) {
            View row = getLayoutInflater().inflate(R.layout.item_manager_room_status, rooms, false);
            ((TextView) row.findViewById(R.id.managerRoomStatusName)).setText(room.name);
            statusLabels.put(room.name, row.findViewById(R.id.managerRoomStatusValue));
            rooms.addView(row);
        }

        if (state != null) {
            date.setTimeInMillis(state.getLong("date", date.getTimeInMillis()));
            startMinutes = state.getInt("start", startMinutes);
            endMinutes = state.getInt("end", endMinutes);
        }
        updateSelection();
        dateButton.setOnClickListener(view -> chooseDate());
        startButton.setOnClickListener(view -> chooseTime(true));
        endButton.setOnClickListener(view -> chooseTime(false));
        checkButton.setOnClickListener(view -> loadRoomStatus());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (checkButton != null) {
            loadRoomStatus();
        }
    }

    @Override
    protected void onPause() {
        loadVersion++;
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong("date", date.getTimeInMillis());
        state.putInt("start", startMinutes);
        state.putInt("end", endMinutes);
    }

    private void chooseDate() {
        new DatePickerDialog(this, (view, year, month, day) -> {
            date.set(year, month, day, 12, 0, 0);
            updateSelection();
        }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void chooseTime(boolean start) {
        int selected = start ? startMinutes : endMinutes;
        new TimePickerDialog(this, (view, hour, minute) -> {
            if (start) {
                startMinutes = hour * 60 + minute;
            } else {
                endMinutes = hour * 60 + minute;
            }
            updateSelection();
        }, selected / 60, selected % 60, true).show();
    }

    private void updateSelection() {
        dateButton.setText(RoomSelection.formatDate(date.getTimeInMillis()));
        startButton.setText(getString(R.string.manager_direct_start, RoomSelection.formatTime(startMinutes)));
        endButton.setText(getString(R.string.manager_direct_end, RoomSelection.formatTime(endMinutes)));
        resetResult(R.string.manager_room_status_ready);
        checkButton.setEnabled(true);
    }

    private void resetResult(int message) {
        loadVersion++;
        for (TextView label : statusLabels.values()) {
            label.setVisibility(View.GONE);
        }
        feedback.setVisibility(View.VISIBLE);
        feedback.setText(message);
    }

    private void loadRoomStatus() {
        if (!session.isManagerSignedIn()) {
            finish();
            return;
        }
        if (startMinutes >= endMinutes) {
            resetResult(R.string.manager_room_status_invalid_time);
            return;
        }

        resetResult(R.string.manager_room_status_loading);
        checkButton.setEnabled(false);
        int version = loadVersion;
        long selectedDate = date.getTimeInMillis();
        int selectedStart = startMinutes;
        int selectedEnd = endMinutes;
        bookingExecutor.execute(() -> {
            try {
                Set<String> reserved = store.reservedRoomNames(selectedDate, selectedStart, selectedEnd);
                runOnUiThread(() -> {
                    if (canShowResult(version)) {
                        showStatuses(reserved);
                    }
                });
            } catch (SQLiteException error) {
                Log.w(TAG, "Could not check reservation status", error);
                runOnUiThread(() -> {
                    if (canShowResult(version)) {
                        feedback.setText(R.string.manager_room_status_error);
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
        checkButton.setEnabled(true);
        return true;
    }

    private void showStatuses(Set<String> reserved) {
        for (Map.Entry<String, TextView> room : statusLabels.entrySet()) {
            boolean booked = reserved.contains(room.getKey());
            TextView label = room.getValue();
            label.setText(booked ? R.string.manager_room_status_booked : R.string.manager_room_status_vacant);
            label.setTextColor(booked ? getColor(R.color.room_booked_text)
                    : getColor(R.color.booking_confirmed_text));
            label.setBackgroundTintList(booked ? null
                    : ColorStateList.valueOf(getColor(R.color.booking_confirmed_background)));
            label.setVisibility(View.VISIBLE);
        }
        feedback.setVisibility(View.GONE);
    }
}

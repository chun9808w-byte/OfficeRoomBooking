package com.example.officeroombooking;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.res.ColorStateList;
import android.database.sqlite.SQLiteException;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;

import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;

public class ManagerRoomStatusActivity extends AppCompatActivity {
    private static final String TAG = "ManagerRoomStatus";

    private final Calendar date = Calendar.getInstance(RoomSelection.officeTimeZone());
    private final Map<Room, View> roomCards = new LinkedHashMap<>();
    private int startMinutes = 9 * 60;
    private int endMinutes = 10 * 60;
    private int loadVersion;
    private EmployeeSession session;
    private SQLiteBookingStore store;
    private Executor bookingExecutor;
    private MaterialButton dateButton;
    private MaterialButton startButton;
    private MaterialButton endButton;
    private MaterialButton retryButton;
    private TextView feedback;
    private final Runnable refreshAtStart = this::loadRoomStatus;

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
        ManagerNavigation.bind(this, R.id.navManagerRoomStatus);

        BookingApplication app = (BookingApplication) getApplication();
        store = new SQLiteBookingStore(app.getDatabaseHelper(), RoomSelection.officeTimeZone());
        bookingExecutor = app.getBookingExecutor();
        dateButton = findViewById(R.id.managerRoomStatusDate);
        startButton = findViewById(R.id.managerRoomStatusStart);
        endButton = findViewById(R.id.managerRoomStatusEnd);
        retryButton = findViewById(R.id.managerRoomStatusCheck);
        feedback = findViewById(R.id.managerRoomStatusFeedback);

        LinearLayout rooms = findViewById(R.id.managerRoomStatusList);
        for (Room room : Room.CATALOGUE) {
            View row = getLayoutInflater().inflate(R.layout.item_manager_room_status, rooms, false);
            row.setClipToOutline(true);
            ((TextView) row.findViewById(R.id.managerRoomStatusName)).setText(room.name);
            ((ImageView) row.findViewById(R.id.managerRoomStatusPhoto)).setImageResource(room.photo);
            ((TextView) row.findViewById(R.id.managerRoomStatusCapacity)).setText(
                    getResources().getQuantityString(R.plurals.attendee_count, room.capacity, room.capacity));
            ViewCompat.setScreenReaderFocusable(row, true);
            roomCards.put(room, row);
            rooms.addView(row);
        }

        if (state != null) {
            date.setTimeInMillis(state.getLong("date", date.getTimeInMillis()));
            startMinutes = state.getInt("start", startMinutes);
            endMinutes = state.getInt("end", endMinutes);
        } else {
            // Start with a future hour and never suggest a slot that crosses midnight.
            int nextHour = Math.max(9, date.get(Calendar.HOUR_OF_DAY) + 1);
            if (nextHour >= 23) {
                date.add(Calendar.DAY_OF_MONTH, 1);
            } else {
                startMinutes = nextHour * 60;
                endMinutes = startMinutes + 60;
            }
        }
        dateButton.setOnClickListener(view -> chooseDate());
        startButton.setOnClickListener(view -> chooseTime(true));
        endButton.setOnClickListener(view -> chooseTime(false));
        retryButton.setOnClickListener(view -> loadRoomStatus());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (retryButton != null) {
            loadRoomStatus();
        }
    }

    @Override
    protected void onPause() {
        loadVersion++;
        if (feedback != null) {
            feedback.removeCallbacks(refreshAtStart);
        }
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
            loadRoomStatus();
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
            loadRoomStatus();
        }, selected / 60, selected % 60, true).show();
    }

    private void updateSelection() {
        dateButton.setText(RoomSelection.formatDate(date.getTimeInMillis()));
        startButton.setText(getString(R.string.manager_direct_start, RoomSelection.formatTime(startMinutes)));
        endButton.setText(getString(R.string.manager_direct_end, RoomSelection.formatTime(endMinutes)));
    }

    private void resetResult(int message) {
        loadVersion++;
        feedback.removeCallbacks(refreshAtStart);
        retryButton.setVisibility(View.GONE);
        for (View card : roomCards.values()) {
            card.setOnClickListener(null);
            card.setClickable(false);
            card.setFocusable(false);
            card.findViewById(R.id.managerRoomStatusValue).setVisibility(View.INVISIBLE);
        }
        feedback.setText(message);
    }

    private void loadRoomStatus() {
        if (!session.isManagerSignedIn()) {
            finish();
            return;
        }
        updateSelection();
        if (startMinutes >= endMinutes) {
            resetResult(R.string.manager_room_status_invalid_time);
            return;
        }

        resetResult(R.string.manager_room_status_loading);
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
                        retryButton.setVisibility(View.VISIBLE);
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

    private long millisUntilStart() {
        Calendar start = (Calendar) date.clone();
        start.set(Calendar.HOUR_OF_DAY, startMinutes / 60);
        start.set(Calendar.MINUTE, startMinutes % 60);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        return start.getTimeInMillis() - System.currentTimeMillis();
    }

    private void showStatuses(Set<String> reserved) {
        long untilStart = millisUntilStart();
        int bookedCount = 0;
        for (Map.Entry<Room, View> entry : roomCards.entrySet()) {
            Room room = entry.getKey();
            View card = entry.getValue();
            boolean booked = reserved.contains(room.name);
            if (booked) {
                bookedCount++;
            }
            TextView label = card.findViewById(R.id.managerRoomStatusValue);
            label.setText(booked ? R.string.manager_room_status_booked : R.string.manager_room_status_vacant);
            label.setTextColor(booked ? getColor(R.color.room_booked_text)
                    : getColor(R.color.booking_confirmed_text));
            label.setBackgroundTintList(booked ? null
                    : ColorStateList.valueOf(getColor(R.color.booking_confirmed_background)));
            label.setVisibility(View.VISIBLE);
            if (untilStart > 0 && !booked) {
                card.setOnClickListener(view -> openBooking(room));
                card.setFocusable(true);
            }
        }

        int vacantCount = roomCards.size() - bookedCount;
        String summary = getString(R.string.manager_room_status_summary, vacantCount, bookedCount);
        if (untilStart <= 0) {
            summary = getString(R.string.manager_room_status_past, summary);
        } else if (vacantCount > 0) {
            summary = getString(R.string.manager_room_status_choose, summary);
            // An open screen must stop offering this slot as soon as it starts.
            feedback.postDelayed(refreshAtStart, untilStart);
        }
        feedback.setText(summary);
    }

    private void openBooking(Room room) {
        if (millisUntilStart() <= 0 || !session.isManagerSignedIn()) {
            loadRoomStatus();
            return;
        }
        ManagerNavigation.bookRoom(this, new RoomSelection(room, date.getTimeInMillis(),
                startMinutes, endMinutes, 1));
    }
}

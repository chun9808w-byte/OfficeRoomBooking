package com.example.officeroombooking;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.database.sqlite.SQLiteException;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;

public class MainActivity extends AppCompatActivity {
    private static final String TAG = "AvailableRooms";
    private static final int MAX_ATTENDEES = 50;

    private final Calendar selectedDate = Calendar.getInstance(RoomSelection.officeTimeZone());
    private int startMinutes = 9 * 60;
    private int endMinutes = 10 * 60;
    private int attendees = 4;
    private int previewCardWidth;

    private SQLiteBookingStore bookingStore;
    private Executor bookingExecutor;
    private int previewVersion;
    private HorizontalScrollView previewScroller;
    private LinearLayout previewList;
    private TextView previewSummary;
    private List<Room> visiblePreviews;

    private final ActivityResultLauncher<Intent> roomFlowLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                int code = result.getResultCode();
                if (code == BookingRequestActivity.RESULT_SHOW_BOOKINGS) {
                    startActivity(new Intent(this, MyBookingsActivity.class));
                } else if (code == RESULT_OK || code == RoomSearchResultsActivity.RESULT_EDIT_ATTENDEES) {
                    ScrollView form = findViewById(R.id.main);
                    form.smoothScrollTo(0, 0);
                    if (code == RoomSearchResultsActivity.RESULT_EDIT_ATTENDEES) {
                        Button capacity = findViewById(R.id.btnCapacity);
                        capacity.post(() -> capacity.performClick());
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!new EmployeeSession(this).isSignedIn()) {
            EmployeeNavigation.openSignIn(this);
            return;
        }
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        EmployeeNavigation.bind(this, R.id.employeeRoomsPage, R.id.navRooms);
        BookingApplication app = (BookingApplication) getApplication();
        bookingStore = new SQLiteBookingStore(app.getDatabaseHelper(), RoomSelection.officeTimeZone());
        bookingExecutor = app.getBookingExecutor();

        if (savedInstanceState != null) {
            selectedDate.setTimeInMillis(savedInstanceState.getLong("date"));
            startMinutes = savedInstanceState.getInt("start");
            endMinutes = savedInstanceState.getInt("end");
            attendees = savedInstanceState.getInt("attendees");
        }
        setUpRoomPreviews();
        setUpSearchControls();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (previewList != null) {
            updateRoomPreviews();
        }
    }

    private void setUpRoomPreviews() {
        previewScroller = findViewById(R.id.roomPreviewScroller);
        previewList = findViewById(R.id.roomPreviewList);
        previewSummary = findViewById(R.id.txtRoomPreviewSummary);
        previewCardWidth = dp(276);
        previewScroller.addOnLayoutChangeListener((view, left, top, right, bottom,
                                                   oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = right - left;
            if (width > 0 && width != oldRight - oldLeft) {
                resizePreviewCards(width);
            }
        });
    }

    private void setUpSearchControls() {
        Button date = findViewById(R.id.btnDate);
        Button start = findViewById(R.id.btnStartTime);
        Button end = findViewById(R.id.btnEndTime);
        Button capacity = findViewById(R.id.btnCapacity);

        date.setText(RoomSelection.formatDate(selectedDate.getTimeInMillis()));
        start.setText(getString(R.string.start_time_value, RoomSelection.formatTime(startMinutes)));
        end.setText(getString(R.string.end_time_value, RoomSelection.formatTime(endMinutes)));
        capacity.setText(attendeeLabel(attendees));
        date.setOnClickListener(view -> pickDate(date));
        start.setOnClickListener(view -> pickTime(start, true));
        end.setOnClickListener(view -> pickTime(end, false));
        capacity.setOnClickListener(view -> pickCapacity(capacity));

        findViewById(R.id.btnSearch).setOnClickListener(view -> {
            RoomSearch search = currentSearch();
            if (!search.isValid()) {
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.invalid_time_title)
                        .setMessage(R.string.invalid_time_message)
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
                return;
            }
            roomFlowLauncher.launch(RoomSearchResultsActivity.open(this, search));
        });
    }

    private void pickDate(Button button) {
        DatePickerDialog picker = new DatePickerDialog(this, (view, year, month, day) -> {
            selectedDate.set(year, month, day);
            button.setText(RoomSelection.formatDate(selectedDate.getTimeInMillis()));
            updateRoomPreviews();
        }, selectedDate.get(Calendar.YEAR), selectedDate.get(Calendar.MONTH),
                selectedDate.get(Calendar.DAY_OF_MONTH));
        Calendar officeToday = Calendar.getInstance(RoomSelection.officeTimeZone());
        Calendar pickerMin = Calendar.getInstance();
        pickerMin.clear();
        pickerMin.set(officeToday.get(Calendar.YEAR), officeToday.get(Calendar.MONTH),
                officeToday.get(Calendar.DAY_OF_MONTH));
        picker.getDatePicker().setMinDate(pickerMin.getTimeInMillis());
        picker.show();
    }

    private void pickTime(Button button, boolean isStart) {
        int minutes = isStart ? startMinutes : endMinutes;
        new TimePickerDialog(this, (view, hour, minute) -> {
            int picked = hour * 60 + minute;
            if (isStart) {
                startMinutes = picked;
            } else {
                endMinutes = picked;
            }
            button.setText(getString(isStart ? R.string.start_time_value : R.string.end_time_value,
                    RoomSelection.formatTime(picked)));
            updateRoomPreviews();
        }, minutes / 60, minutes % 60, true).show();
    }

    private void pickCapacity(Button button) {
        NumberPicker picker = new NumberPicker(this);
        picker.setMinValue(1);
        picker.setMaxValue(MAX_ATTENDEES);
        picker.setWrapSelectorWheel(false);
        picker.setValue(attendees);

        new AlertDialog.Builder(this)
                .setTitle(R.string.attendees_title)
                .setView(picker)
                .setPositiveButton(R.string.apply_filter, (dialog, which) -> {
                    picker.clearFocus();
                    attendees = picker.getValue();
                    button.setText(attendeeLabel(attendees));
                    updateRoomPreviews();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private RoomSearch currentSearch() {
        return new RoomSearch(selectedDate.getTimeInMillis(), startMinutes, endMinutes, attendees);
    }

    private void updateRoomPreviews() {
        RoomSearch search = currentSearch();
        int version = ++previewVersion;
        if (!search.isValid()) {
            showRoomPreviews(Collections.emptyList(), getString(R.string.invalid_time_message));
            return;
        }
        if (!search.anyRoomFits()) {
            showRoomPreviews(Collections.emptyList(), getString(R.string.no_rooms_for_capacity));
            return;
        }

        previewSummary.setText(R.string.availability_checking);
        previewScroller.setVisibility(View.GONE);
        bookingExecutor.execute(() -> {
            try {
                List<Room> rooms = search.availableRooms(bookingStore.reservedRoomNames(search));
                runOnUiThread(() -> {
                    if (isLatestPreview(version)) {
                        showPreviewResults(rooms);
                    }
                });
            } catch (SQLiteException error) {
                Log.w(TAG, "Could not load room previews", error);
                runOnUiThread(() -> {
                    if (isLatestPreview(version)) {
                        showRoomPreviews(Collections.emptyList(), getString(R.string.availability_load_title));
                    }
                });
            }
        });
    }

    private boolean isLatestPreview(int version) {
        return !isFinishing() && !isDestroyed() && version == previewVersion;
    }

    private void showPreviewResults(List<Room> rooms) {
        int count = rooms.size();
        String summary = getResources().getQuantityString(R.plurals.room_results, count, count);
        if (count == 0) {
            summary = getString(R.string.no_rooms_for_period);
        } else if (count > 1) {
            summary = getString(R.string.room_preview_swipe, summary);
        }
        showRoomPreviews(rooms, summary);
    }

    private void showRoomPreviews(List<Room> rooms, String summary) {
        previewSummary.setText(summary);
        previewScroller.setVisibility(rooms.isEmpty() ? View.GONE : View.VISIBLE);
        if (rooms.equals(visiblePreviews)) {
            return;
        }

        boolean resetScroll = visiblePreviews != null;
        visiblePreviews = rooms;
        previewList.removeAllViews();
        for (Room room : rooms) {
            View card = RoomCards.create(getLayoutInflater(), R.layout.item_room_preview, previewList, room,
                    () -> roomFlowLauncher.launch(currentSearch().select(room)
                            .open(this, RoomDetailsActivity.class)));
            card.getLayoutParams().width = previewCardWidth;
            previewList.addView(card);
        }
        if (resetScroll && !rooms.isEmpty()) {
            previewScroller.post(() -> previewScroller.scrollTo(
                    previewScroller.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
                            ? previewList.getWidth() : 0, 0));
        }
    }

    private void resizePreviewCards(int viewportWidth) {
        // Leave enough space to show the edge of the next card on a phone.
        previewCardWidth = Math.min(dp(276), Math.max(1, viewportWidth - dp(58)));
        for (int index = 0; index < previewList.getChildCount(); index++) {
            View card = previewList.getChildAt(index);
            card.getLayoutParams().width = previewCardWidth;
            card.requestLayout();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong("date", selectedDate.getTimeInMillis());
        state.putInt("start", startMinutes);
        state.putInt("end", endMinutes);
        state.putInt("attendees", attendees);
    }

    private String attendeeLabel(int count) {
        return getResources().getQuantityString(R.plurals.attendee_count, count, count);
    }
}

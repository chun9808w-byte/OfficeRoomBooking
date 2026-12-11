package com.example.officeroombooking;

import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteException;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;

public class RoomSearchResultsActivity extends AppCompatActivity {
    static final int RESULT_EDIT_ATTENDEES = RESULT_FIRST_USER + 1;

    private static final String TAG = "RoomSearchResults";
    private static final String DATE = "dateMillis";
    private static final String START = "startMinutes";
    private static final String END = "endMinutes";
    private static final String ATTENDEES = "attendees";

    private RoomSearch search;

    private SQLiteBookingStore bookingStore;
    private Executor bookingExecutor;
    private int searchVersion;
    private LinearLayout roomList;
    private TextView resultsSummary;
    private List<Room> visibleRooms = Collections.emptyList();

    private final ActivityResultLauncher<Intent> detailsLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                int resultCode = result.getResultCode();
                if (resultCode == RESULT_OK || resultCode == BookingRequestActivity.RESULT_SHOW_BOOKINGS) {
                    returnToRooms(resultCode);
                }
            });

    static Intent open(Context context, RoomSearch search) {
        return new Intent(context, RoomSearchResultsActivity.class)
                .putExtra(DATE, search.dateMillis)
                .putExtra(START, search.startMinutes)
                .putExtra(END, search.endMinutes)
                .putExtra(ATTENDEES, search.attendees);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!new EmployeeSession(this).isSignedIn()) {
            EmployeeNavigation.openSignIn(this);
            return;
        }
        Intent query = getIntent();
        search = new RoomSearch(query.getLongExtra(DATE, 0), query.getIntExtra(START, -1),
                query.getIntExtra(END, -1), query.getIntExtra(ATTENDEES, 0));
        if (!search.isValid()) {
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_room_results);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.roomResultsPage), (view, insets) -> {
            Insets padding = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            return insets;
        });

        MaterialToolbar toolbar = findViewById(R.id.roomResultsToolbar);
        toolbar.setNavigationOnClickListener(view -> finish());
        View editSearch = findViewById(R.id.btnEditRoomSearch);
        editSearch.setContentDescription(getString(R.string.edit_results_search_description));
        editSearch.setOnClickListener(view -> returnToRooms(RESULT_OK));
        ((TextView) findViewById(R.id.resultsSearchDate)).setText(RoomSelection.formatDate(search.dateMillis));
        String time = getString(R.string.room_time_range,
                RoomSelection.formatTime(search.startMinutes), RoomSelection.formatTime(search.endMinutes));
        ((TextView) findViewById(R.id.resultsSearchTime)).setText(
                getString(R.string.room_search_summary, time, attendeeLabel(search.attendees)));

        BookingApplication app = (BookingApplication) getApplication();
        bookingStore = new SQLiteBookingStore(app.getDatabaseHelper(), RoomSelection.officeTimeZone());
        bookingExecutor = app.getBookingExecutor();
        roomList = findViewById(R.id.roomListContainer);
        resultsSummary = findViewById(R.id.txtResultsSummary);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (roomList != null) {
            showRooms();
        }
    }

    private void showRooms() {
        int version = ++searchVersion;
        if (!search.anyRoomFits()) {
            renderRooms(Collections.emptyList(), R.string.no_rooms_for_capacity,
                    R.string.no_matching_rooms, R.string.change_search_attendees,
                    () -> returnToRooms(RESULT_EDIT_ATTENDEES));
            return;
        }

        resultsSummary.setText(R.string.availability_checking);
        resultsSummary.setVisibility(View.VISIBLE);
        roomList.setVisibility(View.GONE);
        findViewById(R.id.roomEmptyState).setVisibility(View.GONE);
        bookingExecutor.execute(() -> {
            try {
                List<Room> matches = search.availableRooms(bookingStore.reservedRoomNames(search));
                runOnUiThread(() -> {
                    if (isLatestSearch(version)) {
                        renderRooms(matches, R.string.no_rooms_for_period, R.string.no_rooms_for_period_info,
                                R.string.change_booking_period, () -> returnToRooms(RESULT_OK));
                    }
                });
            } catch (SQLiteException error) {
                Log.w(TAG, "Could not check room availability", error);
                runOnUiThread(() -> {
                    if (isLatestSearch(version)) {
                        renderRooms(Collections.emptyList(), R.string.availability_load_title,
                                R.string.availability_load_message, R.string.availability_retry, this::showRooms);
                    }
                });
            }
        });
    }

    private boolean isLatestSearch(int version) {
        return !isFinishing() && !isDestroyed() && version == searchVersion;
    }

    private void renderRooms(List<Room> rooms, int emptyTitle, int emptyMessage,
                             int actionLabel, Runnable action) {
        if (!rooms.equals(visibleRooms)) {
            roomList.removeAllViews();
            for (Room room : rooms) {
                addRoomCard(room);
            }
            visibleRooms = rooms;
        }

        int count = rooms.size();
        resultsSummary.setText(getResources().getQuantityString(R.plurals.room_results, count, count));
        resultsSummary.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
        roomList.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
        findViewById(R.id.roomEmptyState).setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        if (count == 0) {
            ((TextView) findViewById(R.id.roomEmptyTitle)).setText(emptyTitle);
            ((TextView) findViewById(R.id.txtNoResults)).setText(emptyMessage);
            Button adjust = findViewById(R.id.btnAdjustRoomSearch);
            adjust.setText(actionLabel);
            adjust.setOnClickListener(view -> action.run());
        }
    }

    private void addRoomCard(Room room) {
        roomList.addView(RoomCards.create(getLayoutInflater(), R.layout.item_room, roomList, room,
                () -> detailsLauncher.launch(search.select(room).open(this, RoomDetailsActivity.class))));
    }

    private void returnToRooms(int result) {
        setResult(result);
        finish();
    }

    private String attendeeLabel(int count) {
        return getResources().getQuantityString(R.plurals.attendee_count, count, count);
    }
}

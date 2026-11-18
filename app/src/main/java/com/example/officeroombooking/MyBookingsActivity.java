package com.example.officeroombooking;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.tabs.TabLayout;

import java.util.List;

public class MyBookingsActivity extends AppCompatActivity {
    private static final String TAG = "MyBookings";
    private static final int HISTORY_TAB = 1;

    private BookingStore store;
    private View page;
    private TabLayout tabs;
    private LinearLayout bookingList;
    private View emptyCard;
    private TextView emptyTitle;
    private TextView emptyInfo;

    private final ActivityResultLauncher<Intent> cancellationLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    Snackbar.make(page, R.string.cancellation_request_sent, Snackbar.LENGTH_LONG)
                            .setAnchorView(R.id.employeeNavigation)
                            .show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_my_bookings);

        page = findViewById(R.id.myBookingsPage);
        EmployeeNavigation.bind(this, R.id.myBookingsPage, R.id.navMyBookings);

        store = new BookingStore(this);
        bookingList = findViewById(R.id.myBookingList);
        emptyCard = findViewById(R.id.bookingsEmptyCard);
        emptyTitle = findViewById(R.id.bookingsEmptyTitle);
        emptyInfo = findViewById(R.id.bookingsEmptyInfo);
        tabs = findViewById(R.id.bookingTabs);
        tabs.addTab(tabs.newTab().setText(R.string.bookings_active));
        TabLayout.Tab history = tabs.newTab().setText(R.string.bookings_history);
        tabs.addTab(history, savedInstanceState != null && savedInstanceState.getBoolean("history"));
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                renderBookings();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) { }

            @Override
            public void onTabReselected(TabLayout.Tab tab) { }
        });

    }

    @Override
    protected void onResume() {
        super.onResume();
        renderBookings();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("history", tabs.getSelectedTabPosition() == HISTORY_TAB);
    }

    private void renderBookings() {
        boolean historySelected = tabs.getSelectedTabPosition() == HISTORY_TAB;
        bookingList.removeAllViews();
        List<Booking> bookings;
        try {
            bookings = store.getBookings();
        } catch (IllegalStateException error) {
            Log.w(TAG, "Could not load bookings", error);
            showEmptyState(R.string.bookings_load_error, R.string.bookings_load_error_info);
            return;
        }

        for (int index = bookings.size() - 1; index >= 0; index--) {
            Booking booking = bookings.get(index);
            if ((booking.status == Booking.Status.WITHDRAWN) == historySelected) {
                addBookingCard(booking);
            }
        }
        if (bookingList.getChildCount() == 0) {
            showEmptyState(historySelected ? R.string.bookings_empty_history : R.string.bookings_empty_active,
                    historySelected ? R.string.bookings_empty_history_info : R.string.bookings_empty_active_info);
        } else {
            emptyCard.setVisibility(View.GONE);
            bookingList.setVisibility(View.VISIBLE);
        }
    }

    private void showEmptyState(int title, int description) {
        emptyTitle.setText(title);
        emptyInfo.setText(description);
        emptyCard.setVisibility(View.VISIBLE);
        bookingList.setVisibility(View.GONE);
    }

    private void addBookingCard(Booking booking) {
        View card = getLayoutInflater().inflate(R.layout.item_booking, bookingList, false);
        ((TextView) card.findViewById(R.id.bookingCardTitle)).setText(booking.title);
        ((TextView) card.findViewById(R.id.bookingCardRoom)).setText(booking.roomName);
        String time = getString(R.string.room_time_range,
                RoomSelection.formatTime(booking.startMinutes), RoomSelection.formatTime(booking.endMinutes));
        ((TextView) card.findViewById(R.id.bookingCardPeriod)).setText(getString(
                R.string.booking_card_metadata, RoomSelection.formatDate(booking.dateMillis), time));
        ((TextView) card.findViewById(R.id.bookingCardAttendees)).setText(getResources()
                .getQuantityString(R.plurals.attendee_count, booking.attendees, booking.attendees));
        card.findViewById(R.id.bookingDemoLabel).setVisibility(
                DemoBooking.ID.equals(booking.id) ? View.VISIBLE : View.GONE);
        bindBookingStatus(card, booking);
        bookingList.addView(card);
    }

    private void bindBookingStatus(View card, Booking booking) {
        TextView badge = card.findViewById(R.id.bookingCardStatus);
        MaterialButton action = card.findViewById(R.id.btnBookingAction);
        switch (booking.status) {
            case PENDING:
                badge.setText(R.string.pending_approval);
                action.setText(R.string.withdraw_request);
                action.setContentDescription(getString(R.string.withdraw_request_description, booking.title));
                action.setOnClickListener(view -> confirmWithdrawal(booking));
                break;
            case CONFIRMED:
                badge.setText(R.string.booking_confirmed);
                badge.setBackgroundTintList(ColorStateList.valueOf(0xFFEAF5EF));
                badge.setTextColor(0xFF226141);
                action.setText(R.string.request_cancellation);
                action.setContentDescription(getString(R.string.request_cancellation_description, booking.title));
                action.setOnClickListener(view ->
                        cancellationLauncher.launch(CancellationRequestActivity.open(this, booking.id)));
                break;
            case CANCELLATION_PENDING:
                badge.setText(R.string.cancellation_pending);
                action.setVisibility(View.GONE);
                if (!booking.cancellationReason.isEmpty()) {
                    TextView reason = card.findViewById(R.id.bookingCardReason);
                    reason.setText(getString(R.string.cancellation_reason_summary, booking.cancellationReason));
                    reason.setVisibility(View.VISIBLE);
                }
                break;
            case WITHDRAWN:
                badge.setText(R.string.request_withdrawn);
                badge.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.page_background)));
                badge.setTextColor(getColor(R.color.text_secondary));
                action.setVisibility(View.GONE);
                break;
        }
    }

    private void confirmWithdrawal(Booking booking) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.withdraw_request_confirm)
                .setMessage(getString(R.string.withdraw_request_message, booking.title))
                .setNegativeButton(R.string.keep_request, null)
                .setPositiveButton(R.string.withdraw_request, (dialog, which) -> withdraw(booking.id))
                .show();
    }

    private void withdraw(String bookingId) {
        Booking withdrawn;
        try {
            withdrawn = store.withdraw(bookingId);
        } catch (IllegalStateException error) {
            Log.w(TAG, "Could not withdraw booking", error);
            Snackbar.make(page, R.string.withdraw_request_error, Snackbar.LENGTH_LONG)
                    .setAnchorView(R.id.employeeNavigation).show();
            return;
        }
        renderBookings();
        if (withdrawn == null) {
            Snackbar.make(page, R.string.booking_missing, Snackbar.LENGTH_LONG)
                    .setAnchorView(R.id.employeeNavigation).show();
        } else {
            Snackbar.make(page, R.string.withdraw_request_success, Snackbar.LENGTH_LONG)
                    .setAnchorView(R.id.employeeNavigation)
                    .setAction(R.string.view_booking_history, view -> tabs.selectTab(tabs.getTabAt(HISTORY_TAB)))
                    .show();
        }
    }
}

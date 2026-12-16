package com.example.officeroombooking;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.sqlite.SQLiteException;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.tabs.TabLayout;

import java.util.List;
import java.util.concurrent.Executor;

public class MyBookingsActivity extends AppCompatActivity {
    private static final String TAG = "MyBookings";
    private static final int HISTORY_TAB = 1;
    private static final int DRAFTS_TAB = 2;
    private TabLayout tabs;
    private EmployeeSession session;
    private SQLiteDraftStore drafts;
    private boolean deletingDraft;

    private final ActivityResultLauncher<Intent> draftLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == BookingRequestActivity.RESULT_SHOW_BOOKINGS) {
                    tabs.selectTab(tabs.getTabAt(0));
                }
            });

    private SQLiteBookingStore store;
    private String ownerId;
    private Executor bookingExecutor;
    private int loadVersion;
    private boolean withdrawing;
    private View page;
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
        session = new EmployeeSession(this);
        if (!session.isSignedIn()) {
            EmployeeNavigation.openSignIn(this);
            return;
        }
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_my_bookings);

        page = findViewById(R.id.myBookingsPage);
        EmployeeNavigation.bind(this, R.id.myBookingsPage, R.id.navMyBookings);

        BookingApplication app = (BookingApplication) getApplication();
        ownerId = session.ownerId();
        drafts = new SQLiteDraftStore(app.getDatabaseHelper(), session);
        store = new SQLiteBookingStore(app.getDatabaseHelper(), RoomSelection.officeTimeZone());
        bookingExecutor = app.getBookingExecutor();
        bookingList = findViewById(R.id.myBookingList);
        emptyCard = findViewById(R.id.bookingsEmptyCard);
        emptyTitle = findViewById(R.id.bookingsEmptyTitle);
        emptyInfo = findViewById(R.id.bookingsEmptyInfo);
        tabs = findViewById(R.id.bookingTabs);
        tabs.addTab(tabs.newTab().setText(R.string.bookings_active));
        tabs.addTab(tabs.newTab().setText(R.string.bookings_history));
        tabs.addTab(tabs.newTab().setText(R.string.drafts_tab));
        if (savedInstanceState != null) {
            tabs.selectTab(tabs.getTabAt(savedInstanceState.getInt("tab", 0)));
        }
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
        if (tabs == null) {
            return;
        }
        if (!session.isSignedIn()) {
            EmployeeNavigation.openSignIn(this);
            return;
        }
        renderBookings();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        if (tabs != null) {
            state.putInt("tab", tabs.getSelectedTabPosition());
        }
    }

    private void renderBookings() {
        boolean showDrafts = tabs.getSelectedTabPosition() == DRAFTS_TAB;
        boolean history = tabs.getSelectedTabPosition() == HISTORY_TAB;
        int version = ++loadVersion;
        bookingList.removeAllViews();
        showEmptyState(R.string.bookings_loading, 0);
        bookingExecutor.execute(() -> {
            try {
                Runnable display;
                if (showDrafts) {
                    List<BookingDraft> saved = drafts.list();
                    display = () -> showDrafts(saved);
                } else {
                    List<Booking> bookings = store.listForOwner(ownerId, history);
                    display = () -> showBookings(bookings, history);
                }
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed() && version == loadVersion && session.isSignedIn()) {
                        display.run();
                    }
                });
            } catch (SQLiteException | IllegalArgumentException | SecurityException error) {
                Log.w(TAG, "Could not load bookings", error);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed() && version == loadVersion) {
                        showEmptyState(R.string.bookings_load_error, R.string.bookings_load_error_info);
                    }
                });
            }
        });
    }

    private void showDrafts(List<BookingDraft> saved) {
        if (saved.isEmpty()) {
            showEmptyState(R.string.drafts_empty, R.string.drafts_hint);
            return;
        }
        for (BookingDraft draft : saved) {
            RoomSelection slot = draft.selection;
            View card = getLayoutInflater().inflate(R.layout.item_booking, bookingList, false);
            ((TextView) card.findViewById(R.id.bookingCardTitle)).setText(draft.title);
            ((TextView) card.findViewById(R.id.bookingCardRoom)).setText(slot.room.name);
            ((TextView) card.findViewById(R.id.bookingCardPeriod)).setText(getString(
                    R.string.booking_card_metadata, RoomSelection.formatDate(slot.dateMillis),
                    slot.formatTimeRange(this)));
            ((TextView) card.findViewById(R.id.bookingCardAttendees)).setText(getResources()
                    .getQuantityString(R.plurals.attendee_count, slot.attendees, slot.attendees));
            ((TextView) card.findViewById(R.id.bookingCardStatus)).setText(R.string.draft_badge);
            card.findViewById(R.id.bookingDemoLabel).setVisibility(View.GONE);
            TextView detail = card.findViewById(R.id.bookingCardReason);
            detail.setText(R.string.draft_private);
            detail.setVisibility(View.VISIBLE);

            MaterialButton edit = card.findViewById(R.id.btnBookingAction);
            edit.setText(R.string.draft_open);
            edit.setContentDescription(getString(R.string.draft_open_description, draft.title));
            edit.setOnClickListener(view -> draftLauncher.launch(slot.open(this, BookingRequestActivity.class)
                    .putExtra(BookingRequestActivity.EXTRA_DRAFT_ID, draft.id)));
            MaterialButton delete = card.findViewById(R.id.btnDeleteDraft);
            delete.setVisibility(View.VISIBLE);
            delete.setContentDescription(getString(R.string.draft_delete_description, draft.title));
            delete.setOnClickListener(view -> new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.draft_delete_title)
                    .setMessage(getString(R.string.draft_delete_prompt, draft.title))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.delete_draft, (dialog, which) -> deleteDraft(draft.id))
                    .show());
            bookingList.addView(card);
        }
        emptyCard.setVisibility(View.GONE);
        bookingList.setVisibility(View.VISIBLE);
    }

    private void deleteDraft(String id) {
        if (deletingDraft || !session.isSignedIn()) {
            return;
        }
        deletingDraft = true;
        bookingExecutor.execute(() -> {
            int message;
            try {
                message = drafts.delete(id) ? R.string.draft_deleted : R.string.draft_missing;
            } catch (SQLiteException | SecurityException error) {
                Log.w(TAG, "Could not delete draft", error);
                message = R.string.draft_delete_error;
            }
            int notice = message;
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed() && session.isSignedIn()) {
                    deletingDraft = false;
                    renderBookings();
                    showNotice(notice);
                }
            });
        });
    }

    private void showBookings(List<Booking> bookings, boolean history) {
        if (bookings.isEmpty()) {
            showEmptyState(history ? R.string.bookings_empty_history : R.string.bookings_empty_active,
                    history ? R.string.bookings_empty_history_info : R.string.bookings_empty_active_info);
            return;
        }
        for (Booking booking : bookings) {
            addBookingCard(booking, history);
        }
        emptyCard.setVisibility(View.GONE);
        bookingList.setVisibility(View.VISIBLE);
    }

    private void showEmptyState(int title, int description) {
        emptyTitle.setText(title);
        emptyInfo.setVisibility(description == 0 ? View.GONE : View.VISIBLE);
        if (description != 0) {
            emptyInfo.setText(description);
        }
        emptyCard.setVisibility(View.VISIBLE);
        bookingList.setVisibility(View.GONE);
    }

    private void addBookingCard(Booking booking, boolean history) {
        View card = getLayoutInflater().inflate(R.layout.item_booking, bookingList, false);
        ((TextView) card.findViewById(R.id.bookingCardTitle)).setText(booking.title);
        ((TextView) card.findViewById(R.id.bookingCardRoom)).setText(booking.roomName);
        String time = getString(R.string.room_time_range,
                RoomSelection.formatTime(booking.startMinutes), RoomSelection.formatTime(booking.endMinutes));
        ((TextView) card.findViewById(R.id.bookingCardPeriod)).setText(getString(
                R.string.booking_card_metadata, RoomSelection.formatDate(booking.dateMillis), time));
        ((TextView) card.findViewById(R.id.bookingCardAttendees)).setText(getResources()
                .getQuantityString(R.plurals.attendee_count, booking.attendees, booking.attendees));
        card.findViewById(R.id.bookingDemoLabel).setVisibility(View.GONE);
        bindBookingStatus(card, booking, history);
        bookingList.addView(card);
    }

    private void bindBookingStatus(View card, Booking booking, boolean history) {
        TextView badge = card.findViewById(R.id.bookingCardStatus);
        MaterialButton action = card.findViewById(R.id.btnBookingAction);
        switch (booking.status) {
            case PENDING:
                badge.setText(history ? R.string.booking_expired : R.string.pending_approval);
                action.setText(R.string.withdraw_request);
                action.setContentDescription(getString(R.string.withdraw_request_description, booking.title));
                action.setOnClickListener(view -> confirmWithdrawal(booking));
                break;
            case CONFIRMED:
                badge.setText(history ? R.string.booking_completed : R.string.booking_confirmed);
                badge.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.booking_confirmed_background)));
                badge.setTextColor(getColor(R.color.booking_confirmed_text));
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
            case REJECTED:
                badge.setText(R.string.booking_rejected);
                break;
            case CANCELLED:
                badge.setText(R.string.booking_cancelled);
                break;
        }
        if (history) {
            action.setVisibility(View.GONE);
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
        if (withdrawing) {
            return;
        }
        withdrawing = true;
        bookingExecutor.execute(() -> {
            try {
                boolean updated = store.withdrawPending(bookingId, ownerId);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    withdrawing = false;
                    if (updated && tabs.getSelectedTabPosition() != HISTORY_TAB) {
                        tabs.selectTab(tabs.getTabAt(HISTORY_TAB));
                    } else {
                        renderBookings();
                    }
                    showNotice(updated ? R.string.withdraw_request_success : R.string.booking_missing);
                });
            } catch (SQLiteException error) {
                Log.w(TAG, "Could not withdraw booking", error);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        withdrawing = false;
                        showNotice(R.string.withdraw_request_error);
                    }
                });
            }
        });
    }

    private void showNotice(int text) {
        Snackbar.make(page, text, Snackbar.LENGTH_LONG)
                .setAnchorView(R.id.employeeNavigation)
                .show();
    }
}

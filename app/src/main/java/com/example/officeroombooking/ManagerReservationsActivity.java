package com.example.officeroombooking;

import android.content.res.ColorStateList;
import android.database.sqlite.SQLiteException;
import android.os.Bundle;
import android.text.TextUtils;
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

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;
import java.util.concurrent.Executor;

public class ManagerReservationsActivity extends AppCompatActivity {
    private static final String TAG = "ManagerReservations";

    private EmployeeSession session;
    private SQLiteBookingStore store;
    private Executor bookingExecutor;
    private LinearLayout reservationList;
    private TextView feedback;
    private TabLayout tabs;
    private View emptyCard;
    private TextView notice;
    private MaterialButton retry;
    private BottomNavigationView navigation;
    private int loadVersion;
    private boolean cancelling;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        session = new EmployeeSession(this);
        if (!session.isManagerSignedIn()) {
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_manager_reservations);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.managerReservationsPage), (view, insets) -> {
            Insets padding = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        BookingApplication app = (BookingApplication) getApplication();
        store = new SQLiteBookingStore(app.getDatabaseHelper(), RoomSelection.officeTimeZone());
        bookingExecutor = app.getBookingExecutor();
        reservationList = findViewById(R.id.managerReservationList);
        feedback = findViewById(R.id.managerReservationsFeedback);
        notice = findViewById(R.id.managerReservationNotice);
        emptyCard = findViewById(R.id.managerEmptyCard);
        ((ImageView) emptyCard.findViewById(R.id.managerEmptyIcon))
                .setImageResource(R.drawable.ic_booking_calendar);
        tabs = findViewById(R.id.managerReservationTabs);
        tabs.addTab(tabs.newTab().setText(R.string.manager_all_reservations));
        tabs.addTab(tabs.newTab().setText(R.string.manager_personal_reservations),
                savedInstanceState != null && savedInstanceState.getBoolean("mine"));
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                findViewById(R.id.managerReservationScroll).scrollTo(0, 0);
                if (!cancelling) {
                    loadReservations();
                }
            }

            @Override public void onTabUnselected(TabLayout.Tab tab) { }
            @Override public void onTabReselected(TabLayout.Tab tab) { }
        });
        if (savedInstanceState != null) {
            showNotice(savedInstanceState.getCharSequence("cancellationNotice"));
        }
        retry = findViewById(R.id.btnManagerReservationsRetry);
        retry.setOnClickListener(view -> loadReservations());
        navigation = ManagerNavigation.bind(this, R.id.navManagerReservations);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (reservationList != null && !cancelling) {
            loadReservations();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (notice != null) {
            state.putCharSequence("cancellationNotice", notice.getText());
            state.putBoolean("mine", tabs.getSelectedTabPosition() == 1);
        }
    }

    @Override
    protected void onPause() {
        loadVersion++;
        super.onPause();
    }

    private void loadReservations() {
        if (!session.isManagerSignedIn()) {
            finish();
            return;
        }
        int version = ++loadVersion;
        retry.setVisibility(View.GONE);
        boolean mine = tabs.getSelectedTabPosition() == 1;
        if (reservationList.getChildCount() == 0 && emptyCard.getVisibility() != View.VISIBLE) {
            feedback.setVisibility(View.VISIBLE);
            feedback.setText(R.string.manager_reservations_loading);
        }

        bookingExecutor.execute(() -> {
            try {
                List<Booking> bookings = store.listReservationsForManager(session);
                if (mine) {
                    bookings.removeIf(booking -> !SQLiteBookingStore.ManagerRecipient.SELF.ownerId
                            .equals(booking.ownerId));
                }
                runOnUiThread(() -> {
                    if (canShowResult(version)) {
                        renderReservations(bookings, mine);
                    }
                });
            } catch (SecurityException denied) {
                runOnUiThread(() -> {
                    if (version == loadVersion) {
                        finish();
                    }
                });
            } catch (SQLiteException error) {
                Log.w(TAG, "Could not load reservations", error);
                runOnUiThread(() -> {
                    if (canShowResult(version)) {
                        reservationList.removeAllViews();
                        emptyCard.setVisibility(View.GONE);
                        feedback.setVisibility(View.VISIBLE);
                        feedback.setText(R.string.manager_reservations_load_error);
                        retry.setVisibility(View.VISIBLE);
                    }
                });
            }
        });
    }

    private boolean canShowResult(int version) {
        return version == loadVersion && canUseScreen();
    }

    private boolean canUseScreen() {
        if (isFinishing() || isDestroyed()) {
            return false;
        }
        if (!session.isManagerSignedIn()) {
            finish();
            return false;
        }
        return true;
    }

    private void renderReservations(List<Booking> bookings, boolean mine) {
        reservationList.removeAllViews();
        emptyCard.setVisibility(bookings.isEmpty() ? View.VISIBLE : View.GONE);
        feedback.setVisibility(bookings.isEmpty() ? View.GONE : View.VISIBLE);
        if (bookings.isEmpty()) {
            ((TextView) emptyCard.findViewById(R.id.managerEmptyTitle)).setText(
                    mine ? R.string.manager_mine_empty : R.string.manager_reservations_empty);
            ((TextView) emptyCard.findViewById(R.id.managerEmptyInfo)).setText(
                    mine ? R.string.manager_mine_empty_info : R.string.manager_reservations_empty_info);
            return;
        }
        feedback.setText(getResources().getQuantityString(
                R.plurals.manager_reservations_count, bookings.size(), bookings.size()));

        for (Booking booking : bookings) {
            View card = getLayoutInflater().inflate(R.layout.item_booking, reservationList, false);
            ((TextView) card.findViewById(R.id.bookingCardTitle)).setText(booking.title);
            ((TextView) card.findViewById(R.id.bookingCardRoom)).setText(booking.roomName);
            TextView status = card.findViewById(R.id.bookingCardStatus);
            if (booking.status == Booking.Status.CONFIRMED) {
                status.setText(R.string.booking_confirmed);
                status.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.booking_confirmed_background)));
                status.setTextColor(getColor(R.color.booking_confirmed_text));
            } else {
                status.setText(R.string.cancellation_pending);
            }
            String time = getString(R.string.room_time_range,
                    RoomSelection.formatTime(booking.startMinutes), RoomSelection.formatTime(booking.endMinutes));
            String period = getString(
                    R.string.booking_card_metadata, RoomSelection.formatDate(booking.dateMillis), time);
            ((TextView) card.findViewById(R.id.bookingCardPeriod)).setText(period);
            ((TextView) card.findViewById(R.id.bookingCardAttendees)).setText(getResources().getQuantityString(
                    R.plurals.attendee_count, booking.attendees, booking.attendees));
            TextView owner = card.findViewById(R.id.bookingCardReason);
            if (!mine) {
                String recipient = booking.ownerId;
                if (SQLiteBookingStore.ManagerRecipient.SELF.ownerId.equals(recipient)) {
                    recipient = getString(R.string.manager_owner_self);
                } else if (SQLiteBookingStore.DEMO_OWNER_ID.equals(recipient)) {
                    recipient = getString(R.string.manager_direct_employee);
                }
                owner.setText(getString(R.string.manager_reservations_owner, recipient));
                owner.setVisibility(View.VISIBLE);
            }
            MaterialButton action = card.findViewById(R.id.btnBookingAction);
            if (booking.status == Booking.Status.CONFIRMED) {
                action.setText(R.string.cancel_booking_title);
                action.setContentDescription(getString(R.string.manager_reservation_cancel_description, booking.title));
                action.setOnClickListener(view -> confirmCancellation(booking, period));
            } else {
                action.setVisibility(View.GONE);
            }
            reservationList.addView(card);
        }
    }

    private void confirmCancellation(Booking booking, String period) {
        if (cancelling || !canUseScreen()) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.cancel_booking_title)
                .setMessage(getString(R.string.manager_reservation_cancel_confirmation,
                        booking.title, booking.roomName, period))
                .setNegativeButton(R.string.manager_reservation_keep_booking, null)
                .setPositiveButton(R.string.cancel_booking_title,
                        (dialog, which) -> cancelBooking(booking))
                .show();
    }

    private void cancelBooking(Booking booking) {
        if (cancelling || !canUseScreen()) {
            return;
        }
        cancelling = true;
        loadVersion++;
        navigation.getMenu().setGroupEnabled(0, false);
        showNotice(null);
        findViewById(R.id.managerReservationScroll).scrollTo(0, 0);
        retry.setVisibility(View.GONE);
        feedback.setText(R.string.manager_reservation_cancelling);

        bookingExecutor.execute(() -> {
            try {
                boolean updated = store.cancelConfirmedBooking(session, booking.id);
                String message = updated
                        ? getString(R.string.manager_reservation_cancelled, booking.title)
                        : getString(R.string.cancellation_unavailable);
                runOnUiThread(() -> finishCancellation(message));
            } catch (SecurityException denied) {
                runOnUiThread(this::finish);
            } catch (SQLiteException error) {
                Log.w(TAG, "Could not cancel confirmed reservation", error);
                runOnUiThread(() -> finishCancellation(getString(R.string.manager_reservation_cancellation_error)));
            }
        });
    }

    private void finishCancellation(String message) {
        cancelling = false;
        if (canUseScreen()) {
            navigation.getMenu().setGroupEnabled(0, true);
            showNotice(message);
            loadReservations();
        }
    }

    private void showNotice(CharSequence message) {
        notice.setText(message);
        notice.setVisibility(TextUtils.isEmpty(message) ? View.GONE : View.VISIBLE);
    }
}

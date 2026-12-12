package com.example.officeroombooking;

import android.content.Intent;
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

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;
import java.util.concurrent.Executor;

public class ManagerReviewActivity extends AppCompatActivity {
    private static final String TAG = "ManagerReview";

    private EmployeeSession session;
    private SQLiteBookingStore store;
    private Executor bookingExecutor;
    private LinearLayout requestList;
    private TextView feedback;
    private MaterialButton signOut;
    private MaterialButton newBooking;
    private MaterialButton reservations;
    private MaterialButton roomStatus;
    private boolean savingDecision;
    private int loadVersion;

    private enum Decision {
        APPROVE_BOOKING(R.string.manager_approve_request, R.string.manager_approve_description,
                R.string.manager_approve_confirmation, R.string.manager_approve_action,
                R.string.manager_checking_approval),
        REJECT_BOOKING(R.string.manager_reject_request, R.string.manager_reject_description,
                R.string.manager_reject_confirmation, R.string.manager_reject_action,
                R.string.manager_saving_decision),
        APPROVE_CANCELLATION(R.string.manager_approve_cancellation, R.string.manager_cancel_description,
                R.string.manager_cancel_confirmation, R.string.manager_approve_action,
                R.string.manager_saving_decision);

        final int label;
        final int description;
        final int confirmation;
        final int confirmAction;
        final int progress;

        Decision(int label, int description, int confirmation, int confirmAction, int progress) {
            this.label = label;
            this.description = description;
            this.confirmation = confirmation;
            this.confirmAction = confirmAction;
            this.progress = progress;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        session = new EmployeeSession(this);
        if (!session.isManagerSignedIn()) {
            EmployeeNavigation.openSignIn(this);
            return;
        }
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_manager_review);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.managerReviewPage), (view, insets) -> {
            Insets padding = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            return insets;
        });
        ViewCompat.setAccessibilityHeading(findViewById(R.id.managerReviewTitle), true);
        BookingApplication app = (BookingApplication) getApplication();
        store = new SQLiteBookingStore(app.getDatabaseHelper(), RoomSelection.officeTimeZone());
        bookingExecutor = app.getBookingExecutor();
        requestList = findViewById(R.id.managerRequestList);
        feedback = findViewById(R.id.managerReviewFeedback);
        newBooking = findViewById(R.id.btnManagerNewBooking);
        newBooking.setOnClickListener(view ->
                startActivity(new Intent(this, ManagerDirectBookingActivity.class)));
        reservations = findViewById(R.id.btnManagerReservations);
        reservations.setOnClickListener(view ->
                startActivity(new Intent(this, ManagerReservationsActivity.class)));
        roomStatus = findViewById(R.id.btnManagerRoomStatus);
        roomStatus.setOnClickListener(view ->
                startActivity(new Intent(this, ManagerRoomStatusActivity.class)));
        signOut = findViewById(R.id.btnManagerSignOut);
        signOut.setOnClickListener(view -> {
            session.signOut();
            EmployeeNavigation.openSignIn(this);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (requestList == null) {
            return;
        }
        if (!session.isManagerSignedIn()) {
            EmployeeNavigation.openSignIn(this);
        } else if (!savingDecision) {
            loadRequests(null);
        }
    }

    private void loadRequests(String notice) {
        int version = ++loadVersion;
        requestList.removeAllViews();
        feedback.setText(notice == null ? getString(R.string.manager_loading_requests) : notice);
        bookingExecutor.execute(() -> {
            try {
                List<Booking> requests = store.listActionableForManager(session);
                runOnUiThread(() -> {
                    if (version == loadVersion && canShowManagerReview()) {
                        renderRequests(requests, notice);
                    }
                });
            } catch (SecurityException denied) {
                runOnUiThread(this::canShowManagerReview);
            } catch (SQLiteException error) {
                Log.w(TAG, "Could not load requests for review", error);
                runOnUiThread(() -> {
                    if (version == loadVersion && canShowManagerReview()) {
                        showLoadError(notice);
                    }
                });
            }
        });
    }

    private void renderRequests(List<Booking> requests, String notice) {
        if (notice != null) {
            feedback.setText(notice);
        } else if (requests.isEmpty()) {
            feedback.setText(R.string.manager_no_pending_requests);
        } else {
            feedback.setText(getResources().getQuantityString(
                    R.plurals.manager_pending_count, requests.size(), requests.size()));
        }
        for (Booking request : requests) {
            View card = getLayoutInflater().inflate(R.layout.item_booking, requestList, false);
            boolean cancellation = request.status == Booking.Status.CANCELLATION_PENDING;
            ((TextView) card.findViewById(R.id.bookingCardTitle)).setText(request.title);
            ((TextView) card.findViewById(R.id.bookingCardRoom)).setText(request.roomName);
            ((TextView) card.findViewById(R.id.bookingCardStatus)).setText(
                    cancellation ? R.string.cancellation_pending : R.string.pending_approval);
            String time = getString(R.string.room_time_range, RoomSelection.formatTime(request.startMinutes),
                    RoomSelection.formatTime(request.endMinutes));
            ((TextView) card.findViewById(R.id.bookingCardPeriod)).setText(getString(
                    R.string.booking_card_metadata, RoomSelection.formatDate(request.dateMillis), time));
            ((TextView) card.findViewById(R.id.bookingCardAttendees)).setText(getResources().getQuantityString(
                    R.plurals.attendee_count, request.attendees, request.attendees));
            TextView details = card.findViewById(R.id.bookingCardReason);
            String owner = getString(R.string.manager_request_owner, request.ownerId);
            if (cancellation && !request.cancellationReason.isEmpty()) {
                details.setText(owner + "\n" + getString(R.string.cancellation_reason_summary,
                        request.cancellationReason));
            } else {
                details.setText(owner);
            }
            details.setVisibility(View.VISIBLE);

            MaterialButton primary = card.findViewById(R.id.btnBookingAction);
            bindDecision(primary, request,
                    cancellation ? Decision.APPROVE_CANCELLATION : Decision.APPROVE_BOOKING);
            if (!cancellation) {
                MaterialButton reject = card.findViewById(R.id.btnManagerRejectRequest);
                reject.setVisibility(View.VISIBLE);
                bindDecision(reject, request, Decision.REJECT_BOOKING);
            }
            requestList.addView(card);
        }
    }

    private void bindDecision(MaterialButton button, Booking request, Decision decision) {
        button.setText(decision.label);
        button.setContentDescription(getString(decision.description, request.title));
        button.setOnClickListener(view -> confirmDecision(request, decision));
    }

    private void showLoadError(String notice) {
        String error = getString(R.string.manager_load_error);
        feedback.setText(notice == null ? error : notice + "\n" + error);
        MaterialButton retry = new MaterialButton(this);
        retry.setText(R.string.availability_retry);
        retry.setOnClickListener(button -> loadRequests(notice));
        requestList.addView(retry);
    }

    private void confirmDecision(Booking request, Decision decision) {
        if (savingDecision || !canShowManagerReview()) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(decision.label)
                .setMessage(getString(decision.confirmation, request.title))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(decision.confirmAction,
                        (dialog, selected) -> saveDecision(request, decision))
                .show();
    }

    private void saveDecision(Booking request, Decision decision) {
        if (savingDecision || !canShowManagerReview()) {
            return;
        }
        savingDecision = true;
        signOut.setEnabled(false);
        newBooking.setEnabled(false);
        reservations.setEnabled(false);
        roomStatus.setEnabled(false);
        requestList.removeAllViews();
        feedback.setText(decision.progress);
        bookingExecutor.execute(() -> {
            try {
                String notice = applyDecision(request, decision);
                runOnUiThread(() -> finishDecision(notice));
            } catch (SecurityException denied) {
                runOnUiThread(this::canShowManagerReview);
            } catch (SQLiteException error) {
                Log.w(TAG, "Could not save Manager decision", error);
                runOnUiThread(() -> finishDecision(getString(R.string.manager_decision_error)));
            }
        });
    }

    private String applyDecision(Booking request, Decision decision) {
        switch (decision) {
            case APPROVE_BOOKING:
                return approvalMessage(store.approvePendingRequest(session, request.id), request.title);
            case REJECT_BOOKING:
                return store.rejectPendingRequest(session, request.id)
                        ? getString(R.string.manager_rejection_succeeded, request.title)
                        : getString(R.string.manager_request_unavailable);
            case APPROVE_CANCELLATION:
                return store.approveCancellation(session, request.id)
                        ? getString(R.string.manager_cancellation_succeeded, request.title)
                        : getString(R.string.manager_request_unavailable);
            default:
                throw new IllegalArgumentException("Unknown Manager decision: " + decision);
        }
    }

    private void finishDecision(String notice) {
        if (canShowManagerReview()) {
            savingDecision = false;
            signOut.setEnabled(true);
            newBooking.setEnabled(true);
            reservations.setEnabled(true);
            roomStatus.setEnabled(true);
            loadRequests(notice);
        }
    }

    private String approvalMessage(SQLiteBookingStore.ApprovalResult result, String title) {
        switch (result) {
            case APPROVED:
                return getString(R.string.manager_approval_succeeded, title);
            case ROOM_UNAVAILABLE:
                return getString(R.string.manager_approval_conflict, title);
            default:
                return getString(R.string.manager_request_unavailable);
        }
    }

    private boolean canShowManagerReview() {
        if (isFinishing() || isDestroyed()) {
            return false;
        }
        if (!session.isManagerSignedIn()) {
            EmployeeNavigation.openSignIn(this);
            return false;
        }
        return true;
    }
}

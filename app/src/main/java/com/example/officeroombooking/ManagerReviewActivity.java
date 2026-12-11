package com.example.officeroombooking;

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
    private boolean approving;
    private int loadVersion;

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
        } else if (!approving) {
            loadRequests(null);
        }
    }

    private void loadRequests(String notice) {
        int version = ++loadVersion;
        requestList.removeAllViews();
        feedback.setText(notice == null ? getString(R.string.manager_loading_requests) : notice);
        bookingExecutor.execute(() -> {
            try {
                List<Booking> requests = store.listPendingForManager(session);
                runOnUiThread(() -> {
                    if (version == loadVersion && canShowManagerReview()) {
                        renderRequests(requests, notice);
                    }
                });
            } catch (SecurityException denied) {
                runOnUiThread(this::canShowManagerReview);
            } catch (SQLiteException error) {
                Log.w(TAG, "Could not load pending requests", error);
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
            ((TextView) card.findViewById(R.id.bookingCardTitle)).setText(request.title);
            ((TextView) card.findViewById(R.id.bookingCardRoom)).setText(request.roomName);
            ((TextView) card.findViewById(R.id.bookingCardStatus)).setText(R.string.pending_approval);
            String time = getString(R.string.room_time_range, RoomSelection.formatTime(request.startMinutes),
                    RoomSelection.formatTime(request.endMinutes));
            ((TextView) card.findViewById(R.id.bookingCardPeriod)).setText(getString(
                    R.string.booking_card_metadata, RoomSelection.formatDate(request.dateMillis), time));
            ((TextView) card.findViewById(R.id.bookingCardAttendees)).setText(getResources().getQuantityString(
                    R.plurals.attendee_count, request.attendees, request.attendees));
            TextView owner = card.findViewById(R.id.bookingCardReason);
            owner.setText(getString(R.string.manager_request_owner, request.ownerId));
            owner.setVisibility(View.VISIBLE);
            MaterialButton approve = card.findViewById(R.id.btnBookingAction);
            approve.setText(R.string.manager_approve_request);
            approve.setContentDescription(getString(R.string.manager_approve_description, request.title));
            approve.setOnClickListener(button -> confirmApproval(request));
            requestList.addView(card);
        }
    }

    private void showLoadError(String notice) {
        String error = getString(R.string.manager_load_error);
        feedback.setText(notice == null ? error : notice + "\n" + error);
        MaterialButton retry = new MaterialButton(this);
        retry.setText(R.string.availability_retry);
        retry.setOnClickListener(button -> loadRequests(notice));
        requestList.addView(retry);
    }

    private void confirmApproval(Booking request) {
        if (approving || !canShowManagerReview()) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.manager_approve_request)
                .setMessage(getString(R.string.manager_approve_confirmation, request.title))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.manager_approve_action,
                        (dialog, selected) -> approve(request))
                .show();
    }

    private void approve(Booking request) {
        if (approving || !canShowManagerReview()) {
            return;
        }
        approving = true;
        signOut.setEnabled(false);
        requestList.removeAllViews();
        feedback.setText(R.string.manager_checking_approval);
        bookingExecutor.execute(() -> {
            try {
                SQLiteBookingStore.ApprovalResult result = store.approvePendingRequest(session, request.id);
                runOnUiThread(() -> finishApproval(approvalMessage(result, request.title)));
            } catch (SecurityException denied) {
                runOnUiThread(this::canShowManagerReview);
            } catch (SQLiteException error) {
                Log.w(TAG, "Could not approve booking", error);
                runOnUiThread(() -> finishApproval(getString(R.string.manager_approval_error)));
            }
        });
    }

    private void finishApproval(String notice) {
        if (canShowManagerReview()) {
            approving = false;
            signOut.setEnabled(true);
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

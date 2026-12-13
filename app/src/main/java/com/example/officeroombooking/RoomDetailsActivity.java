package com.example.officeroombooking;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;

public class RoomDetailsActivity extends AppCompatActivity {
    private final ActivityResultLauncher<Intent> bookingRequestLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                int resultCode = result.getResultCode();
                if (resultCode == BookingRequestActivity.RESULT_SHOW_BOOKINGS) {
                    setResult(resultCode);
                    finish();
                } else if (resultCode == RESULT_OK) {
                    finish();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!new EmployeeSession(this).isSignedIn()) {
            EmployeeNavigation.openSignIn(this);
            return;
        }
        RoomSelection selection = RoomSelection.fromIntent(getIntent());
        if (selection == null) {
            finish();
            return;
        }
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_room_details);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.roomDetailsPage), (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        MaterialToolbar toolbar = findViewById(R.id.roomDetailsToolbar);
        toolbar.setNavigationOnClickListener(view -> finish());
        Room room = selection.room;
        ((ImageView) findViewById(R.id.detailsPhoto)).setImageResource(room.photo);
        ((TextView) findViewById(R.id.detailsRoomName)).setText(room.name);
        ViewCompat.setAccessibilityHeading(findViewById(R.id.detailsRoomName), true);
        String capacity = getResources().getQuantityString(
                R.plurals.attendee_count, room.capacity, room.capacity);
        ((TextView) findViewById(R.id.detailsCapacity)).setText(
                getString(R.string.room_capacity, capacity));
        ((TextView) findViewById(R.id.detailsFacilities)).setText(room.facilities);
        ((TextView) findViewById(R.id.detailsDate)).setText(
                RoomSelection.formatDate(selection.dateMillis));
        ((TextView) findViewById(R.id.detailsTime)).setText(selection.formatTimeRange(this));
        ((TextView) findViewById(R.id.detailsGroupFit)).setText(getString(
                R.string.room_fits_group, selection.attendees));

        findViewById(R.id.btnEditBookingTime).setOnClickListener(view -> {
            setResult(RESULT_OK);
            finish();
        });
        findViewById(R.id.btnContinueToBooking).setOnClickListener(view ->
                bookingRequestLauncher.launch(selection.open(this, BookingRequestActivity.class)));
    }
}

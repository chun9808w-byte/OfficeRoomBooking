package com.example.officeroombooking;

import android.app.Activity;
import android.content.Intent;

import androidx.annotation.IdRes;

import com.google.android.material.bottomnavigation.BottomNavigationView;

final class ManagerNavigation {
    private ManagerNavigation() { }

    static BottomNavigationView bind(Activity screen, @IdRes int selected) {
        BottomNavigationView navigation = screen.findViewById(R.id.managerNavigation);
        navigation.setSelectedItemId(selected);
        navigation.setOnItemSelectedListener(item -> {
            int destination = item.getItemId();
            if (destination == selected) {
                return true;
            }
            if (screen.isFinishing()) {
                return false;
            }

            Class<? extends Activity> target;
            if (destination == R.id.navManagerReview) {
                target = ManagerReviewActivity.class;
            } else if (destination == R.id.navManagerNewBooking) {
                target = ManagerDirectBookingActivity.class;
            } else if (destination == R.id.navManagerReservations) {
                target = ManagerReservationsActivity.class;
            } else if (destination == R.id.navManagerRoomStatus) {
                target = ManagerRoomStatusActivity.class;
            } else {
                return false;
            }
            screen.startActivity(new Intent(screen, target)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            if (selected != R.id.navManagerReview) {
                screen.finish();
            }
            return false;
        });
        return navigation;
    }
}

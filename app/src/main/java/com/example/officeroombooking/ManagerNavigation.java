package com.example.officeroombooking;

import android.app.Activity;
import android.content.Intent;

import androidx.annotation.IdRes;

import com.google.android.material.bottomnavigation.BottomNavigationView;

final class ManagerNavigation {
    static final String EXTRA_ROOM_INDEX = "managerRoomIndex";

    private ManagerNavigation() { }

    static BottomNavigationView bind(Activity screen, @IdRes int selected) {
        BottomNavigationView navigation = screen.findViewById(R.id.managerNavigation);
        navigation.setSelectedItemId(selected);
        navigation.setOnItemSelectedListener(item -> {
            int destination = item.getItemId();
            if (destination == selected) {
                return true;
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
            open(screen, new Intent(screen, target));
            // Each activity keeps its own highlighted tab when brought back to the front.
            return false;
        });
        return navigation;
    }

    static void bookRoom(Activity screen, RoomSelection slot) {
        open(screen, slot.open(screen, ManagerDirectBookingActivity.class));
    }

    static void bookRoom(Activity screen, int roomIndex) {
        open(screen, new Intent(screen, ManagerDirectBookingActivity.class)
                .putExtra(EXTRA_ROOM_INDEX, roomIndex));
    }

    private static void open(Activity screen, Intent intent) {
        if (!screen.isFinishing() && !screen.isDestroyed()) {
            // Keep one instance per tab, including any unfinished booking or time selection.
            screen.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        }
    }
}

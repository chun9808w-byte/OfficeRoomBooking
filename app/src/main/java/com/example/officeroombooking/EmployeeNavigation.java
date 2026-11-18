package com.example.officeroombooking;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;

import androidx.annotation.IdRes;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.bottomnavigation.BottomNavigationView;

final class EmployeeNavigation {
    private EmployeeNavigation() { }

    static void bind(Activity screen, @IdRes int pageId, @IdRes int selected) {
        ViewCompat.setOnApplyWindowInsetsListener(screen.findViewById(pageId), (page, insets) -> {
            Insets padding = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            page.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        BottomNavigationView navigation = screen.findViewById(R.id.employeeNavigation);
        navigation.setSelectedItemId(selected);
        navigation.setOnItemSelectedListener(item -> {
            int destination = item.getItemId();
            if (destination == selected) {
                return true;
            }
            if (destination != R.id.navRooms) {
                Class<? extends Activity> nextScreen = destination == R.id.navMyBookings
                        ? MyBookingsActivity.class : EmployeeProfileActivity.class;
                screen.startActivity(new Intent(screen, nextScreen)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION));
            }
            // Rooms remains at the bottom of the stack with the employee's search selections.
            if (selected != R.id.navRooms) {
                finishWithoutAnimation(screen);
            }
            return false;
        });
    }

    @SuppressWarnings("deprecation")
    private static void finishWithoutAnimation(Activity screen) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            screen.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0);
            screen.finish();
        } else {
            screen.finish();
            screen.overridePendingTransition(0, 0);
        }
    }

    static void openSignIn(Activity screen) {
        screen.startActivity(new Intent(screen, EmployeeSignInActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        screen.finish();
    }
}

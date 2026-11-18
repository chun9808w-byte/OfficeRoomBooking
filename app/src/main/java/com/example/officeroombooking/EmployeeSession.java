package com.example.officeroombooking;

import android.content.Context;
import android.content.SharedPreferences;

final class EmployeeSession {
    private static final String PREFERENCES_NAME = "employee_session";
    private static final String SIGNED_IN_KEY = "signed_in";

    private final SharedPreferences preferences;

    EmployeeSession(Context context) {
        preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE);
    }

    boolean isSignedIn() {
        return preferences.getBoolean(SIGNED_IN_KEY, false);
    }

    void signIn() {
        preferences.edit().putBoolean(SIGNED_IN_KEY, true).apply();
    }

    void signOut() {
        preferences.edit().remove(SIGNED_IN_KEY).apply();
    }
}

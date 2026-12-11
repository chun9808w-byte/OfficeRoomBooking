package com.example.officeroombooking;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;

final class EmployeeSession {
    private static final String PREFERENCES_NAME = "employee_session";
    private static final String LEGACY_EMPLOYEE_KEY = "signed_in";
    private static final String ROLE_KEY = "demo_role";
    private static final String EMPLOYEE_ROLE = "employee";
    private static final String MANAGER_ROLE = "manager";

    // Public test credentials for the offline demo. No real credentials are stored here.
    private static final String DEMO_MANAGER_USERNAME = "manager.demo";
    private static final String DEMO_MANAGER_CODE = "office-demo";

    private final SharedPreferences preferences;
    private final boolean debugBuild;

    EmployeeSession(Context context) {
        preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE);
        debugBuild = (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }

    boolean isSignedIn() {
        String role = preferences.getString(ROLE_KEY, null);
        return EMPLOYEE_ROLE.equals(role)
                || (role == null && preferences.getBoolean(LEGACY_EMPLOYEE_KEY, false));
    }

    void signIn() {
        saveRole(EMPLOYEE_ROLE);
    }

    boolean isManagerDemoAvailable() {
        return debugBuild;
    }

    boolean signInAsDemoManager(String username, String code) {
        if (!debugBuild || !DEMO_MANAGER_USERNAME.equals(username.trim())
                || !DEMO_MANAGER_CODE.equals(code)) {
            return false;
        }
        saveRole(MANAGER_ROLE);
        return true;
    }

    boolean isManagerSignedIn() {
        return debugBuild && MANAGER_ROLE.equals(preferences.getString(ROLE_KEY, null));
    }

    void signOut() {
        preferences.edit().remove(ROLE_KEY).remove(LEGACY_EMPLOYEE_KEY).apply();
    }

    private void saveRole(String role) {
        preferences.edit().putString(ROLE_KEY, role).remove(LEGACY_EMPLOYEE_KEY).apply();
    }
}

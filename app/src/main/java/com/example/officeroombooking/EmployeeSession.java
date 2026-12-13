package com.example.officeroombooking;

import android.content.Context;

/** In-memory session for both roles. Old prototype preferences never grant access. */
final class EmployeeSession {
    private final BookingApplication app;
    private final String initialOwner;

    EmployeeSession(Context context) {
        app = (BookingApplication) context.getApplicationContext();
        Account current = app.account;
        initialOwner = current == null ? null : current.ownerId;
    }

    boolean isSignedIn() {
        return hasRole("employee");
    }

    boolean isManagerSignedIn() {
        return hasRole("manager");
    }

    private boolean hasRole(String role) {
        Account current = app.account;
        return current != null && current.ownerId.equals(initialOwner) && role.equals(current.role);
    }

    String ownerId() {
        return initialOwner;
    }

    void signOut() {
        app.account = null;
    }
}

package com.example.officeroombooking;

/** Debug builds also support two public, local-only accounts. */
public final class DebugBookingApplication extends BookingApplication {
    private final OfflineAccounts demo = new OfflineAccounts();
    private BookingDatabaseHelper demoDatabase;

    @Override public void onCreate() {
        super.onCreate();
        demoDatabase = new BookingDatabaseHelper(this, "offline_demo.db");
    }

    @Override AccountDirectory directoryForLogin(String username) {
        // Choose before the request. A failed API call never starts a demo session.
        return demo.recognises(username) ? demo : api;
    }

    @Override AccountDirectory currentDirectory() {
        return demo.owns(account) ? demo : api;
    }

    @Override public BookingDatabaseHelper getDatabaseHelper() {
        return inOfflineDemo() ? demoDatabase : super.getDatabaseHelper();
    }
}

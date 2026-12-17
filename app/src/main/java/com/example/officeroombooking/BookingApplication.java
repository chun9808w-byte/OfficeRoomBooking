package com.example.officeroombooking;

import android.app.Application;
import android.database.sqlite.SQLiteException;
import android.util.Log;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public class BookingApplication extends Application {

    private static final String TAG = "BookingDatabase";

    private final Executor bookingExecutor = Executors.newSingleThreadExecutor();

    final Executor apiExecutor = Executors.newSingleThreadExecutor();
    final CourseworkApi api = new CourseworkApi();
    volatile Account account;
    private BookingDatabaseHelper databaseHelper;

    @Override
    public void onCreate() {
        super.onCreate();

        databaseHelper = new BookingDatabaseHelper(this);

        bookingExecutor.execute(() -> {
            try {
                databaseHelper.getWritableDatabase();
                Log.i(TAG, "Booking database opened successfully");
            } catch (SQLiteException error) {
                Log.e(TAG, "Could not open booking database", error);
            }

        });
    }

    AccountDirectory directoryForLogin(String username) {
        return api;
    }

    AccountDirectory currentDirectory() {
        return api;
    }

    boolean inOfflineDemo() {
        return currentDirectory() != api;
    }

    public BookingDatabaseHelper getDatabaseHelper() {
        return databaseHelper;
    }

    Executor getBookingExecutor() {
        return bookingExecutor;
    }
}

package com.example.officeroombooking;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteOpenHelper;

public class BookingDatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "office_accounts_" + BuildConfig.STUDENT_ID + ".db";
    private static final int DATABASE_VERSION = 1;

    public BookingDatabaseHelper(Context context) {
        super(context.getApplicationContext(),
                DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(
                "CREATE TABLE bookings (" +
                        "id TEXT NOT NULL PRIMARY KEY, " +
                        "owner_id TEXT NOT NULL " +
                        "CHECK(length(trim(owner_id)) > 0), " +
                        "room_name TEXT NOT NULL " +
                        "CHECK(length(trim(room_name)) > 0), " +
                        "title TEXT NOT NULL " +
                        "CHECK(length(trim(title)) > 0), " +
                        "start_at INTEGER NOT NULL, " +
                        "end_at INTEGER NOT NULL CHECK(end_at > start_at), " +
                        "attendees INTEGER NOT NULL CHECK(attendees > 0), " +
                        "status TEXT NOT NULL DEFAULT 'pending' " +
                        "CHECK(status IN (" +
                        "'pending', 'confirmed', 'cancellation_pending', " +
                        "'withdrawn', 'rejected', 'cancelled')), " +
                        "submitted_at INTEGER NOT NULL, " +
                        "cancellation_reason TEXT NOT NULL DEFAULT '', " +
                        "cancellation_requested_at INTEGER, " +
                        "CHECK(status <> 'cancellation_pending' " +
                        "OR cancellation_requested_at IS NOT NULL)" +
                        ")"
        );

        db.execSQL(
                "CREATE INDEX idx_bookings_owner_start " +
                        "ON bookings(owner_id, start_at, submitted_at, id)"
        );

        db.execSQL(
                "CREATE INDEX idx_bookings_room_period " +
                        "ON bookings(room_name, start_at, end_at)"
        );
    }

    @Override
    public void onUpgrade(SQLiteDatabase db,
                          int oldVersion, int newVersion) {
        throw new SQLiteException(
                "No database migration defined from version "
                        + oldVersion + " to " + newVersion);
    }
}

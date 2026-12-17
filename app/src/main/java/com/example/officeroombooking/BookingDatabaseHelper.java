package com.example.officeroombooking;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteOpenHelper;

public class BookingDatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "office_accounts_" + BuildConfig.STUDENT_ID + ".db";
    private static final int DATABASE_VERSION = 2;

    public BookingDatabaseHelper(Context context) {
        this(context, DATABASE_NAME);
    }

    BookingDatabaseHelper(Context context, String databaseName) {
        super(context.getApplicationContext(), databaseName, null, DATABASE_VERSION);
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
        createDrafts(db);
    }

    private static void createDrafts(SQLiteDatabase db) {
        // Unsubmitted work is private and never participates in reservation queries.
        db.execSQL("CREATE TABLE booking_drafts (" +
                "id TEXT PRIMARY KEY NOT NULL, " +
                "owner_id TEXT NOT NULL CHECK(length(trim(owner_id)) > 0), " +
                "room_name TEXT NOT NULL CHECK(length(trim(room_name)) > 0), " +
                "title TEXT NOT NULL CHECK(length(trim(title)) > 0), " +
                "date_millis INTEGER NOT NULL CHECK(date_millis > 0), " +
                "start_minutes INTEGER NOT NULL CHECK(start_minutes BETWEEN 0 AND 1439), " +
                "end_minutes INTEGER NOT NULL CHECK(end_minutes BETWEEN start_minutes + 1 AND 1439), " +
                "attendees INTEGER NOT NULL CHECK(attendees > 0), " +
                "updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_draft_owner ON booking_drafts(owner_id, updated_at DESC, id)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db,
                          int oldVersion, int newVersion) {
        if (oldVersion == 1 && newVersion == 2) {
            createDrafts(db);
            return;
        }
        throw new SQLiteException(
                "No database migration defined from version "
                        + oldVersion + " to " + newVersion);
    }
}

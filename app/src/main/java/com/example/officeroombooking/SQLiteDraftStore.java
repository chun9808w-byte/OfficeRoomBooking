package com.example.officeroombooking;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import java.util.ArrayList;
import java.util.List;

/** Accessed on the booking executor. The session supplies the owner, never a form field. */
final class SQLiteDraftStore {
    private static final String TABLE = "booking_drafts";
    private static final String OWNED = "id = ? AND owner_id = ?";
    private final BookingDatabaseHelper helper;
    private final EmployeeSession session;

    SQLiteDraftStore(BookingDatabaseHelper helper, EmployeeSession session) {
        this.helper = helper;
        this.session = session;
    }

    private String owner() {
        if (!session.isSignedIn()) {
            throw new SecurityException("Employee session required");
        }
        return session.ownerId();
    }

    void save(BookingDraft draft, boolean editing) {
        String ownerId = owner();
        RoomSelection slot = draft.selection;
        ContentValues values = new ContentValues();
        values.put("title", draft.title);
        values.put("attendees", slot.attendees);
        values.put("updated_at", System.currentTimeMillis());
        SQLiteDatabase db = helper.getWritableDatabase();
        if (editing) {
            if (db.update(TABLE, values, OWNED, new String[]{draft.id, ownerId}) != 1) {
                throw new SQLiteException("Draft no longer available");
            }
        } else {
            values.put("id", draft.id);
            values.put("owner_id", ownerId);
            values.put("room_name", slot.room.name);
            values.put("date_millis", slot.dateMillis);
            values.put("start_minutes", slot.startMinutes);
            values.put("end_minutes", slot.endMinutes);
            db.insertOrThrow(TABLE, null, values);
        }
    }

    List<BookingDraft> list() {
        List<BookingDraft> result = new ArrayList<>();
        try (Cursor rows = helper.getReadableDatabase().query(TABLE, null, "owner_id = ?",
                new String[]{owner()}, null, null, "updated_at DESC, id ASC")) {
            while (rows.moveToNext()) {
                result.add(read(rows));
            }
        }
        return result;
    }

    BookingDraft find(String id) {
        try (Cursor rows = helper.getReadableDatabase().query(TABLE, null, OWNED,
                new String[]{id, owner()}, null, null, null)) {
            return rows.moveToFirst() ? read(rows) : null;
        }
    }

    boolean delete(String id) {
        return remove(helper.getWritableDatabase(), id, owner());
    }

    static boolean remove(SQLiteDatabase db, String id, String ownerId) {
        return db.delete(TABLE, OWNED, new String[]{id, ownerId}) == 1;
    }

    private static BookingDraft read(Cursor row) {
        String name = row.getString(row.getColumnIndexOrThrow("room_name"));
        for (Room room : Room.CATALOGUE) {
            if (room.name.equals(name)) {
                RoomSelection slot = new RoomSelection(room,
                        row.getLong(row.getColumnIndexOrThrow("date_millis")),
                        row.getInt(row.getColumnIndexOrThrow("start_minutes")),
                        row.getInt(row.getColumnIndexOrThrow("end_minutes")),
                        row.getInt(row.getColumnIndexOrThrow("attendees")));
                return new BookingDraft(row.getString(row.getColumnIndexOrThrow("id")),
                        row.getString(row.getColumnIndexOrThrow("title")), slot);
            }
        }
        throw new SQLiteException("Draft room unavailable");
    }
}

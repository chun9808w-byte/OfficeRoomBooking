package com.example.officeroombooking;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

final class SQLiteBookingStore {


    private static final String BOOKING_COLUMNS =
            "id, room_name, title, start_at, end_at, attendees, status, cancellation_reason, "
                    + "owner_id, submitted_at, cancellation_requested_at";
    private static final String RESERVING_STATUS = "status IN ('confirmed', 'cancellation_pending')";
    private static final String OVERLAP_CONDITION = "start_at < ? AND end_at > ?";
    private static final String ACTIVE_CONDITION =
            "((status = 'pending' AND start_at > ?) "
                    + "OR (status IN ('confirmed', 'cancellation_pending') AND end_at > ?))";

    private final BookingDatabaseHelper databaseHelper;
    private final TimeZone officeTimeZone;

    SQLiteBookingStore(BookingDatabaseHelper databaseHelper, TimeZone officeTimeZone) {
        this.databaseHelper = databaseHelper;
        this.officeTimeZone = officeTimeZone;
    }
    static final class ConflictException extends RuntimeException {
        final boolean roomUnavailable;

        ConflictException(boolean roomUnavailable) {
            this.roomUnavailable = roomUnavailable;
        }
    }

    // Call from a worker thread with the current account's ID.
    Booking submitPending(Booking request, String ownerId, boolean fromDraft) {
        if (ownerId == null || ownerId.trim().isEmpty()) {
            throw new IllegalArgumentException("A pending request needs an owner.");
        }
        if (request.status != Booking.Status.PENDING) {
            throw new IllegalArgumentException("New requests must be pending.");
        }

        long startAt = slotTimestamp(request.dateMillis, request.startMinutes);
        long endAt = slotTimestamp(request.dateMillis, request.endMinutes);

        SQLiteDatabase db = databaseHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            // A retry from the same form can return the already saved booking.
            Booking existing = findForOwner(request.id, ownerId);
            if (existing != null) {
                db.setTransactionSuccessful();
                return existing;
            }

            long now = System.currentTimeMillis();
            if (startAt <= now || endAt <= startAt) {
                throw new IllegalArgumentException("Choose a future start and a later end.");
            }

            try (Cursor conflict = db.rawQuery(
                    "SELECT status FROM bookings "
                            + "WHERE room_name = ? AND " + OVERLAP_CONDITION + " "
                            + "AND (" + RESERVING_STATUS + " "
                            + "OR (status = 'pending' AND owner_id = ? AND start_at > ?)) "
                            + "ORDER BY CASE WHEN status = 'pending' THEN 1 ELSE 0 END LIMIT 1",
                    new String[] {request.roomName, Long.toString(endAt),
                            Long.toString(startAt), ownerId, Long.toString(now)})) {
                if (conflict.moveToFirst()) {
                    throw new ConflictException(!"pending".equals(conflict.getString(0)));
                }
            }

            ContentValues values = new ContentValues();
            values.put("id", request.id);
            values.put("owner_id", ownerId);
            values.put("room_name", request.roomName);
            values.put("title", request.title);
            values.put("start_at", startAt);
            values.put("end_at", endAt);
            values.put("attendees", request.attendees);
            values.put("status", Booking.Status.PENDING.storageCode);
            values.put("submitted_at", now);

            db.insertOrThrow("bookings", null, values);
            // An unsuccessful submission rolls back both changes and keeps the draft.
            if (fromDraft && !SQLiteDraftStore.remove(db, request.id, ownerId)) {
                throw new SQLiteException("Draft is no longer available");
            }
            Booking saved = findForOwner(request.id, ownerId);
            db.setTransactionSuccessful();
            return saved;
        } finally {
            db.endTransaction();
        }
    }

    // Check reservations across all owners. The caller receives room names only.
    Set<String> reservedRoomNames(RoomSearch search) {
        return reservedRoomNames(search.dateMillis, search.startMinutes, search.endMinutes);
    }

    Set<String> reservedRoomNames(long dateMillis, int startMinutes, int endMinutes) {
        long startAt = slotTimestamp(dateMillis, startMinutes);
        long endAt = slotTimestamp(dateMillis, endMinutes);
        Set<String> rooms = new HashSet<>();
        try (Cursor rows = databaseHelper.getReadableDatabase().rawQuery(
                "SELECT DISTINCT room_name FROM bookings WHERE " + RESERVING_STATUS
                        + " AND " + OVERLAP_CONDITION,
                new String[] {Long.toString(endAt), Long.toString(startAt)})) {
            while (rows.moveToNext()) {
                rooms.add(rows.getString(0));
            }
        }
        return rooms;
    }

    // Call from a worker thread. The caller supplies the current account's ID.
    Booking findForOwner(String bookingId, String ownerId) {
        requireOwnerId(ownerId);
        try (Cursor row = databaseHelper.getReadableDatabase().rawQuery(
                "SELECT " + BOOKING_COLUMNS + " FROM bookings WHERE id = ? AND owner_id = ?",
                new String[] {bookingId, ownerId})) {
            return row.moveToFirst() ? readBooking(row) : null;
        }
    }

    // Call from a worker thread. History contains all of this owner's inactive bookings.
    List<Booking> listForOwner(String ownerId, boolean history) {
        requireOwnerId(ownerId);
        String now = Long.toString(System.currentTimeMillis());
        String condition = history ? "NOT " + ACTIVE_CONDITION : ACTIVE_CONDITION;
        String startOrder = history ? "DESC" : "ASC";
        String sql = "SELECT " + BOOKING_COLUMNS + " FROM bookings WHERE owner_id = ? AND "
                + condition + " ORDER BY start_at " + startOrder + ", submitted_at ASC, id ASC";

        List<Booking> bookings = new ArrayList<>();
        try (Cursor row = databaseHelper.getReadableDatabase().rawQuery(sql,
                new String[] {ownerId, now, now})) {
            while (row.moveToNext()) {
                bookings.add(readBooking(row));
            }
        }
        return bookings;
    }

    Booking findCancellableForOwner(String bookingId, String ownerId) {
        requireOwnerId(ownerId);
        try (Cursor row = databaseHelper.getReadableDatabase().rawQuery(
                "SELECT " + BOOKING_COLUMNS + " FROM bookings WHERE id = ? AND owner_id = ? "
                        + "AND status = 'confirmed' AND end_at > ?",
                new String[] {bookingId, ownerId, Long.toString(System.currentTimeMillis())})) {
            return row.moveToFirst() ? readBooking(row) : null;
        }
    }

    boolean withdrawPending(String bookingId, String ownerId) {
        requireOwnerId(ownerId);
        SQLiteDatabase db = databaseHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("status", Booking.Status.WITHDRAWN.storageCode);
        return db.update("bookings", values,
                "id = ? AND owner_id = ? AND status = 'pending' AND start_at > ?",
                new String[] {bookingId, ownerId, Long.toString(System.currentTimeMillis())}) == 1;
    }

    boolean requestCancellation(String bookingId, String ownerId, String reason) {
        requireOwnerId(ownerId);
        SQLiteDatabase db = databaseHelper.getWritableDatabase();
        long now = System.currentTimeMillis();
        ContentValues values = new ContentValues();
        values.put("status", Booking.Status.CANCELLATION_PENDING.storageCode);
        values.put("cancellation_reason", reason);
        values.put("cancellation_requested_at", now);
        return db.update("bookings", values,
                "id = ? AND owner_id = ? AND status = 'confirmed' AND end_at > ?",
                new String[] {bookingId, ownerId, Long.toString(now)}) == 1;
    }

    // Checks availability and saves the confirmed reservation in one write transaction.
    Booking createManagerBooking(EmployeeSession session, String id, Account recipient,
                                 String title, RoomSelection selection) {
        requireManager(session);
        if (!session.ownerId().equals(recipient.ownerId) && !"employee".equals(recipient.role)) {
            throw new SecurityException("Invalid booking recipient");
        }
        if (title.trim().isEmpty() || selection.attendees < 1 || selection.attendees > selection.room.capacity) {
            throw new IllegalArgumentException("Enter a title and a valid attendee count.");
        }

        long startAt = slotTimestamp(selection.dateMillis, selection.startMinutes);
        long endAt = slotTimestamp(selection.dateMillis, selection.endMinutes);
        SQLiteDatabase db = databaseHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            requireManager(session);
            Booking existing = findForOwner(id, recipient.ownerId);
            if (existing != null) {
                db.setTransactionSuccessful();
                return existing;
            }

            long now = System.currentTimeMillis();
            if (startAt <= now || endAt <= startAt) {
                throw new IllegalArgumentException("Choose a future start and a later end.");
            }
            if (hasReservationOverlap(db, selection.room.name, startAt, endAt)) {
                throw new ConflictException(true);
            }

            ContentValues values = new ContentValues();
            values.put("id", id);
            values.put("owner_id", recipient.ownerId);
            values.put("room_name", selection.room.name);
            values.put("title", title);
            values.put("start_at", startAt);
            values.put("end_at", endAt);
            values.put("attendees", selection.attendees);
            values.put("status", Booking.Status.CONFIRMED.storageCode);
            values.put("submitted_at", now);
            db.insertOrThrow("bookings", null, values);
            Booking saved = findForOwner(id, recipient.ownerId);
            db.setTransactionSuccessful();
            return saved;
        } finally {
            db.endTransaction();
        }
    }

    private boolean hasReservationOverlap(SQLiteDatabase db, String roomName, long startAt, long endAt) {
        try (Cursor conflicts = db.rawQuery(
                "SELECT 1 FROM bookings WHERE room_name = ? AND " + RESERVING_STATUS
                        + " AND " + OVERLAP_CONDITION + " LIMIT 1",
                new String[] {roomName, Long.toString(endAt), Long.toString(startAt)})) {
            return conflicts.moveToFirst();
        }
    }

    enum ApprovalResult {
        APPROVED, ROOM_UNAVAILABLE, NOT_ACTIONABLE
    }

    List<Booking> listActionableForManager(EmployeeSession session) {
        requireManager(session);
        String now = Long.toString(System.currentTimeMillis());
        List<Booking> requests = new ArrayList<>();
        try (Cursor rows = databaseHelper.getReadableDatabase().rawQuery(
                "SELECT " + BOOKING_COLUMNS + " FROM bookings"
                        + " WHERE (status = 'pending' AND start_at > ?)"
                        + " OR (status = 'cancellation_pending' AND end_at > ?)"
                        + " ORDER BY CASE WHEN status = 'cancellation_pending'"
                        + " THEN cancellation_requested_at ELSE submitted_at END ASC, id ASC",
                new String[] {now, now})) {
            while (rows.moveToNext()) {
                requests.add(readBooking(rows));
            }
        }
        return requests;
    }

    List<Booking> listReservationsForManager(EmployeeSession session) {
        requireManager(session);
        String now = Long.toString(System.currentTimeMillis());
        List<Booking> reservations = new ArrayList<>();
        try (Cursor rows = databaseHelper.getReadableDatabase().rawQuery(
                "SELECT " + BOOKING_COLUMNS + " FROM bookings"
                        + " WHERE " + RESERVING_STATUS + " AND end_at > ?"
                        + " ORDER BY start_at ASC, submitted_at ASC, id ASC",
                new String[] {now})) {
            while (rows.moveToNext()) {
                reservations.add(readBooking(rows));
            }
        }
        return reservations;
    }

    ApprovalResult approvePendingRequest(EmployeeSession session, String bookingId) {
        requireManager(session);
        SQLiteDatabase db = databaseHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            requireManager(session);
            String[] pendingArgs = {bookingId, Long.toString(System.currentTimeMillis())};
            String pending = "id = ? AND status = 'pending' AND start_at > ?";
            String roomName;
            long startAt;
            long endAt;
            try (Cursor request = db.query("bookings", new String[] {"room_name", "start_at", "end_at"},
                    pending, pendingArgs, null, null, null)) {
                if (!request.moveToFirst()) {
                    return ApprovalResult.NOT_ACTIONABLE;
                }
                roomName = request.getString(0);
                startAt = request.getLong(1);
                endAt = request.getLong(2);
            }

            // The check and update share the same write transaction.
            if (hasReservationOverlap(db, roomName, startAt, endAt)) {
                return ApprovalResult.ROOM_UNAVAILABLE;
            }

            ContentValues values = new ContentValues();
            values.put("status", Booking.Status.CONFIRMED.storageCode);
            pendingArgs[1] = Long.toString(System.currentTimeMillis());
            if (db.update("bookings", values, pending, pendingArgs) != 1) {
                return ApprovalResult.NOT_ACTIONABLE;
            }
            db.setTransactionSuccessful();
            return ApprovalResult.APPROVED;
        } finally {
            db.endTransaction();
        }
    }

    boolean rejectPendingRequest(EmployeeSession session, String bookingId) {
        return updateManagerBookingStatus(session, bookingId, Booking.Status.REJECTED,
                "id = ? AND status = 'pending' AND start_at > ?");
    }

    boolean approveCancellation(EmployeeSession session, String bookingId) {
        return updateManagerBookingStatus(session, bookingId, Booking.Status.CANCELLED,
                "id = ? AND status = 'cancellation_pending' AND end_at > ?");
    }

    boolean cancelConfirmedBooking(EmployeeSession session, String bookingId) {
        return updateManagerBookingStatus(session, bookingId, Booking.Status.CANCELLED,
                "id = ? AND status = 'confirmed' AND end_at > ?");
    }

    private boolean updateManagerBookingStatus(EmployeeSession session, String bookingId,
            Booking.Status status, String eligibleBooking) {
        requireManager(session);
        SQLiteDatabase db = databaseHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            requireManager(session);
            ContentValues values = new ContentValues();
            values.put("status", status.storageCode);
            int updated = db.update("bookings", values, eligibleBooking,
                    new String[] {bookingId, Long.toString(System.currentTimeMillis())});
            db.setTransactionSuccessful();
            return updated == 1;
        } finally {
            db.endTransaction();
        }
    }

    private static void requireManager(EmployeeSession session) {
        if (!session.isManagerSignedIn()) {
            throw new SecurityException("Manager access required.");
        }
    }

    private static void requireOwnerId(String ownerId) {
        if (ownerId == null || ownerId.trim().isEmpty()) {
            throw new IllegalArgumentException("A booking lookup needs an owner ID.");
        }
    }

    private Booking readBooking(Cursor row) {
        long startAt = row.getLong(3);
        Long cancellationRequestedAt = row.isNull(10) ? null : row.getLong(10);
        return new Booking(
                row.getString(0), row.getString(1), row.getString(2),
                startAt, minutesOfDay(startAt), minutesOfDay(row.getLong(4)),
                row.getInt(5), readStatus(row.getString(6)), row.getString(7),
                row.getString(8), row.getLong(9), cancellationRequestedAt);
    }

    private long slotTimestamp(long dateMillis, int minutes) {
        if (minutes < 0 || minutes >= 24 * 60) {
            throw new IllegalArgumentException("Time must be within the selected date.");
        }

        Calendar slot = Calendar.getInstance(officeTimeZone);
        slot.setLenient(false);
        slot.setTimeInMillis(dateMillis);
        slot.set(Calendar.HOUR_OF_DAY, minutes / 60);
        slot.set(Calendar.MINUTE, minutes % 60);
        slot.set(Calendar.SECOND, 0);
        slot.set(Calendar.MILLISECOND, 0);
        return slot.getTimeInMillis();
    }

    private int minutesOfDay(long timestamp) {
        Calendar time = Calendar.getInstance(officeTimeZone);
        time.setTimeInMillis(timestamp);
        return time.get(Calendar.HOUR_OF_DAY) * 60 + time.get(Calendar.MINUTE);
    }

    private static Booking.Status readStatus(String storageCode) {
        for (Booking.Status status : Booking.Status.values()) {
            if (status.storageCode.equals(storageCode)) {
                return status;
            }
        }
        throw new SQLiteException("Unknown booking status: " + storageCode);
    }
}

package com.example.officeroombooking;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class BookingStore {
    private static final String PREFERENCES_NAME = "booking_requests";
    private static final String BOOKINGS_KEY = "bookings";
    private static final String STATUS_KEY = "status";
    private static final String CANCELLATION_REASON_KEY = "cancellationReason";
    // All store instances share one preference file within the app process.
    private static final Object STORE_LOCK = new Object();

    private final SharedPreferences preferences;

    static final class ConflictException extends RuntimeException {
        final boolean roomUnavailable;

        private ConflictException(boolean roomUnavailable) {
            super(roomUnavailable ? "The room is already reserved for that time."
                    : "You already have a pending request for that room and time.");
            this.roomUnavailable = roomUnavailable;
        }
    }

    BookingStore(Context context) {
        preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE);
    }

    Booking submit(Booking request) {
        return storeIfAbsent(request, Booking.Status.PENDING);
    }

    Booking ensureDemoBooking(Booking confirmed) {
        return storeIfAbsent(confirmed, Booking.Status.CONFIRMED);
    }

    private Booking storeIfAbsent(Booking request, Booking.Status expectedStatus) {
        synchronized (STORE_LOCK) {
            try {
                String previousValue = preferences.getString(BOOKINGS_KEY, null);
                JSONArray entries = readEntries(previousValue);
                List<Booking> bookings = readBookings(entries);
                for (Booking existing : bookings) {
                    if (existing.id.equals(request.id)) {
                        return existing;
                    }
                }

                if (request.status != expectedStatus) {
                    throw new IllegalArgumentException("A new booking must have status "
                            + expectedStatus.storageCode + ".");
                }
                if (expectedStatus == Booking.Status.PENDING) {
                    checkConflicts(request, bookings);
                }
                entries.put(writeBooking(request));
                saveEntries(entries, previousValue);
                return request;
            } catch (JSONException | ClassCastException error) {
                throw new IllegalStateException("Could not read the stored booking requests.", error);
            }
        }
    }

    private static void checkConflicts(Booking request, List<Booking> bookings) {
        boolean pendingConflict = false;
        for (Booking existing : bookings) {
            if (existing.status == Booking.Status.WITHDRAWN
                    || !existing.overlaps(request.roomName, request.dateMillis,
                    request.startMinutes, request.endMinutes)) {
                continue;
            }
            if (existing.reservesRoom()) {
                throw new ConflictException(true);
            }
            pendingConflict = true;
        }
        if (pendingConflict) {
            throw new ConflictException(false);
        }
    }

    Booking withdraw(String id) {
        return updateStatus(id, Booking.Status.PENDING, Booking.Status.WITHDRAWN, null);
    }

    Booking requestCancellation(String id, String reason) {
        return updateStatus(id, Booking.Status.CONFIRMED, Booking.Status.CANCELLATION_PENDING,
                reason == null ? "" : reason);
    }

    private Booking updateStatus(String id, Booking.Status expectedStatus, Booking.Status newStatus,
            String cancellationReason) {
        synchronized (STORE_LOCK) {
            try {
                String previousValue = preferences.getString(BOOKINGS_KEY, null);
                JSONArray entries = readEntries(previousValue);
                List<Booking> bookings = readBookings(entries);
                for (int index = 0; index < bookings.size(); index++) {
                    Booking existing = bookings.get(index);
                    if (!existing.id.equals(id)) {
                        continue;
                    }
                    if (existing.status == newStatus) {
                        return existing;
                    }
                    if (existing.status != expectedStatus) {
                        return null;
                    }
                    JSONObject entry = entries.getJSONObject(index);
                    entry.put(STATUS_KEY, newStatus.storageCode);
                    if (cancellationReason != null) {
                        entry.put(CANCELLATION_REASON_KEY, cancellationReason);
                    }
                    Booking updated = readBooking(entry);
                    saveEntries(entries, previousValue);
                    return updated;
                }
                return null;
            } catch (JSONException | ClassCastException error) {
                throw new IllegalStateException("Could not read the stored booking requests.", error);
            }
        }
    }

    List<Booking> getBookings() {
        synchronized (STORE_LOCK) {
            try {
                return readBookings(readEntries(preferences.getString(BOOKINGS_KEY, null)));
            } catch (JSONException | ClassCastException error) {
                throw new IllegalStateException("Could not read the stored booking requests.", error);
            }
        }
    }

    private void saveEntries(JSONArray entries, String previousValue) {
        if (!preferences.edit().putString(BOOKINGS_KEY, entries.toString()).commit()) {
            // A failed commit can still change the in-memory preference value.
            preferences.edit().putString(BOOKINGS_KEY, previousValue).commit();
            throw new IllegalStateException("Could not save the booking request.");
        }
    }

    private static JSONArray readEntries(String value) throws JSONException {
        return value == null ? new JSONArray() : new JSONArray(value);
    }

    private static List<Booking> readBookings(JSONArray entries) throws JSONException {
        List<Booking> bookings = new ArrayList<>(entries.length());
        for (int index = 0; index < entries.length(); index++) {
            bookings.add(readBooking(entries.getJSONObject(index)));
        }
        return bookings;
    }

    private static Booking readBooking(JSONObject entry) throws JSONException {
        return new Booking(entry.getString("id"), entry.getString("roomName"),
                entry.getString("title"), entry.getLong("dateMillis"),
                entry.getInt("startMinutes"), entry.getInt("endMinutes"),
                entry.getInt("attendees"), readStatus(entry),
                entry.optString(CANCELLATION_REASON_KEY, ""));
    }

    private static Booking.Status readStatus(JSONObject entry) throws JSONException {
        if (!entry.has(STATUS_KEY)) {
            return Booking.Status.PENDING;
        }
        String code = entry.getString(STATUS_KEY);
        for (Booking.Status status : Booking.Status.values()) {
            if (status.storageCode.equals(code)) {
                return status;
            }
        }
        throw new JSONException("Unknown booking status.");
    }

    private static JSONObject writeBooking(Booking request) throws JSONException {
        return new JSONObject()
                .put("id", request.id)
                .put("roomName", request.roomName)
                .put("title", request.title)
                .put("dateMillis", request.dateMillis)
                .put("startMinutes", request.startMinutes)
                .put("endMinutes", request.endMinutes)
                .put("attendees", request.attendees)
                .put(STATUS_KEY, request.status.storageCode)
                .put(CANCELLATION_REASON_KEY, request.cancellationReason);
    }
}

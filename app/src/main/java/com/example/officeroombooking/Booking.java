package com.example.officeroombooking;

import java.util.Calendar;
import java.util.Objects;

final class Booking {
    enum Status {
        PENDING("pending"),
        CONFIRMED("confirmed"),
        CANCELLATION_PENDING("cancellation_pending"),
        WITHDRAWN("withdrawn"),
        REJECTED("rejected"),
        CANCELLED("cancelled");

        final String storageCode;

        Status(String storageCode) {
            this.storageCode = storageCode;
        }
    }

    final String id;
    final String roomName;
    final String title;
    final long dateMillis;
    final int startMinutes;
    final int endMinutes;
    final int attendees;
    final Status status;
    final String cancellationReason;
    // Null means ownership or timing is unknown in a legacy record.
    final String ownerId;
    final Long submittedAt;
    final Long cancellationRequestedAt;


    Booking(String id, String roomName, String title, long dateMillis,
            int startMinutes, int endMinutes, int attendees) {
        this(id, roomName, title, dateMillis, startMinutes, endMinutes, attendees, Status.PENDING);
    }

    Booking(String id, String roomName, String title, long dateMillis,
            int startMinutes, int endMinutes, int attendees, Status status) {
        this(id, roomName, title, dateMillis, startMinutes, endMinutes, attendees, status, "");
    }

    Booking(String id, String roomName, String title, long dateMillis,
            int startMinutes, int endMinutes, int attendees,
            Status status, String cancellationReason) {
        this(id, roomName, title, dateMillis, startMinutes, endMinutes,
                attendees, status, cancellationReason, null, null, null);
    }

    Booking(String id, String roomName, String title, long dateMillis,
            int startMinutes, int endMinutes, int attendees,
            Status status, String cancellationReason,
            String ownerId, Long submittedAt, Long cancellationRequestedAt) {
        this.id = Objects.requireNonNull(id);
        this.roomName = Objects.requireNonNull(roomName);
        this.title = Objects.requireNonNull(title);
        this.dateMillis = dateMillis;
        this.startMinutes = startMinutes;
        this.endMinutes = endMinutes;
        this.attendees = attendees;
        this.status = Objects.requireNonNull(status);
        this.cancellationReason = Objects.requireNonNull(cancellationReason);

        if (ownerId != null) {
            if (ownerId.trim().isEmpty()) {
                throw new IllegalArgumentException("An owner ID must not be blank.");
            }
            if (submittedAt == null) {
                throw new IllegalArgumentException("An owned booking needs a submission timestamp.");
            }
            if (status == Status.CANCELLATION_PENDING && cancellationRequestedAt == null) {
                throw new IllegalArgumentException("A cancellation request needs a timestamp.");
            }
        }

        this.ownerId = ownerId;
        this.submittedAt = submittedAt;
        this.cancellationRequestedAt = cancellationRequestedAt;
    }

    boolean reservesRoom() {
        return status == Status.CONFIRMED || status == Status.CANCELLATION_PENDING;
    }

    boolean overlaps(String roomName, long dateMillis, int startMinutes, int endMinutes) {
        if (!this.roomName.equals(roomName)
                || Math.max(this.startMinutes, startMinutes) >= Math.min(this.endMinutes, endMinutes)) {
            return false;
        }
        Calendar date = Calendar.getInstance();
        date.setTimeInMillis(this.dateMillis);
        int era = date.get(Calendar.ERA);
        int year = date.get(Calendar.YEAR);
        int day = date.get(Calendar.DAY_OF_YEAR);

        date.setTimeInMillis(dateMillis);
        return date.get(Calendar.ERA) == era
                && date.get(Calendar.YEAR) == year
                && date.get(Calendar.DAY_OF_YEAR) == day;
    }
}
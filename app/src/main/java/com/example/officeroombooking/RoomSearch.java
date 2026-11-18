package com.example.officeroombooking;

import java.util.ArrayList;
import java.util.List;

final class RoomSearch {
    final long dateMillis;
    final int startMinutes;
    final int endMinutes;
    final int attendees;

    RoomSearch(long dateMillis, int startMinutes, int endMinutes, int attendees) {
        this.dateMillis = dateMillis;
        this.startMinutes = startMinutes;
        this.endMinutes = endMinutes;
        this.attendees = attendees;
    }

    boolean isValid() {
        return dateMillis > 0 && startMinutes >= 0 && startMinutes < endMinutes
                && endMinutes < 24 * 60 && attendees > 0;
    }

    boolean anyRoomFits() {
        for (Room room : Room.CATALOGUE) {
            if (room.capacity >= attendees) {
                return true;
            }
        }
        return false;
    }

    List<Room> availableRooms(List<Booking> bookings) {
        List<Room> available = new ArrayList<>();
        for (Room room : Room.CATALOGUE) {
            if (room.capacity >= attendees && isAvailable(room, bookings)) {
                available.add(room);
            }
        }
        return available;
    }

    private boolean isAvailable(Room room, List<Booking> bookings) {
        for (Booking booking : bookings) {
            if (booking.reservesRoom()
                    && booking.overlaps(room.name, dateMillis, startMinutes, endMinutes)) {
                return false;
            }
        }
        return true;
    }

    RoomSelection select(Room room) {
        return new RoomSelection(room, dateMillis, startMinutes, endMinutes, attendees);
    }
}

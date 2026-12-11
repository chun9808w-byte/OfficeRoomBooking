package com.example.officeroombooking;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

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

    List<Room> availableRooms(Set<String> reservedRooms) {
        List<Room> available = new ArrayList<>();
        for (Room room : Room.CATALOGUE) {
            if (room.capacity >= attendees && !reservedRooms.contains(room.name)) {
                available.add(room);
            }
        }
        return available;
    }

    RoomSelection select(Room room) {
        return new RoomSelection(room, dateMillis, startMinutes, endMinutes, attendees);
    }
}

package com.example.officeroombooking;

import androidx.annotation.DrawableRes;

final class Room {
    // Sample capacities and facilities for the Employee prototype.
    static final Room[] CATALOGUE = {
            new Room("Meeting Room 1", 6, "Wi-Fi, display, whiteboard", R.drawable.meeting_room_1_card),
            new Room("Meeting Room 2", 8, "Whiteboard", R.drawable.meeting_room_2),
            new Room("Meeting Room 3", 10, "Display, video conferencing", R.drawable.meeting_room_3),
            new Room("Meeting Room 4", 12, "Display, whiteboard", R.drawable.meeting_room_4),
            new Room("Meeting Room 5", 16, "Video conferencing, Wi-Fi", R.drawable.meeting_room_5),
            new Room("Seminar Room 1", 30, "Projection screen, Wi-Fi", R.drawable.seminar_room_1),
            new Room("Seminar Room 2", 40, "Projector, sound system", R.drawable.seminar_room_2)
    };

    final String name;
    final int capacity;
    final String facilities;
    final int photo;

    private Room(String name, int capacity, String facilities, @DrawableRes int photo) {
        this.name = name;
        this.capacity = capacity;
        this.facilities = facilities;
        this.photo = photo;
    }
}

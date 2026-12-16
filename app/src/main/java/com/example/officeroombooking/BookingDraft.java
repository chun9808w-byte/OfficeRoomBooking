package com.example.officeroombooking;

final class BookingDraft {
    final String id;
    final String title;
    final RoomSelection selection;

    BookingDraft(String id, String title, RoomSelection selection) {
        if (id == null || id.trim().isEmpty() || title == null || title.trim().isEmpty()
                || selection == null || selection.room == null || selection.dateMillis <= 0
                || selection.startMinutes < 0 || selection.endMinutes >= 1440
                || selection.startMinutes >= selection.endMinutes
                || selection.attendees < 1 || selection.attendees > selection.room.capacity) {
            throw new IllegalArgumentException("Invalid draft");
        }
        this.id = id;
        this.title = title.trim();
        this.selection = selection;
    }
}

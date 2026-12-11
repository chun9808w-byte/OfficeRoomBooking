package com.example.officeroombooking;

import android.content.Context;
import android.content.Intent;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;


final class RoomSelection {
    private static final String ROOM = "room";
    private static final String DATE = "dateMillis";
    private static final String START = "startMinutes";
    private static final String END = "endMinutes";
    private static final String ATTENDEES = "attendees";

    final Room room;
    final long dateMillis;
    final int startMinutes;
    final int endMinutes;
    final int attendees;

    RoomSelection(Room room, long dateMillis, int startMinutes, int endMinutes, int attendees) {
        this.room = room;
        this.dateMillis = dateMillis;
        this.startMinutes = startMinutes;
        this.endMinutes = endMinutes;
        this.attendees = attendees;
    }

    Intent open(Context context, Class<?> activity) {
        return new Intent(context, activity)
                .putExtra(ROOM, room.name)
                .putExtra(DATE, dateMillis)
                .putExtra(START, startMinutes)
                .putExtra(END, endMinutes)
                .putExtra(ATTENDEES, attendees);
    }

    static RoomSelection fromIntent(Intent intent) {
        String roomName = intent.getStringExtra(ROOM);
        long date = intent.getLongExtra(DATE, 0);
        int start = intent.getIntExtra(START, -1);
        int end = intent.getIntExtra(END, -1);
        int attendees = intent.getIntExtra(ATTENDEES, 0);
        if (date <= 0 || start < 0 || end >= 24 * 60 || start >= end || attendees < 1) {
            return null;
        }
        for (Room room : Room.CATALOGUE) {
            if (room.name.equals(roomName) && attendees <= room.capacity) {
                return new RoomSelection(room, date, start, end, attendees);
            }
        }
        return null;
    }

    String formatTimeRange(Context context) {
        return context.getString(R.string.room_time_range,
                formatTime(startMinutes), formatTime(endMinutes));
    }

    static TimeZone officeTimeZone() {
        return TimeZone.getTimeZone("Asia/Kuala_Lumpur");
    }

    static String formatDate(long dateMillis) {
        SimpleDateFormat format = new SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault());
        format.setTimeZone(officeTimeZone());
        return format.format(new Date(dateMillis));
    }

    static String formatTime(int minutes) {
        return String.format(Locale.getDefault(), "%02d:%02d", minutes / 60, minutes % 60);
    }
}
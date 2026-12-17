package com.example.officeroombooking;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.LayoutRes;

final class RoomCards {
    private RoomCards() { }

    static View create(LayoutInflater inflater, @LayoutRes int layout, ViewGroup parent,
                       Room room, Runnable openDetails) {
        Context context = inflater.getContext();
        View card = inflater.inflate(layout, parent, false);
        card.setClipToOutline(true);
        String capacity = context.getResources().getQuantityString(
                R.plurals.attendee_count, room.capacity, room.capacity);
        ((ImageView) card.findViewById(R.id.imgRoom)).setImageResource(room.photo);
        ((TextView) card.findViewById(R.id.txtRoomName)).setText(room.name);
        ((TextView) card.findViewById(R.id.txtCapacity)).setText(capacity);
        ((TextView) card.findViewById(R.id.txtFacilities)).setText(room.facilities);
        card.setContentDescription(context.getString(
                R.string.room_card_description, room.name, capacity, room.facilities));
        card.setOnClickListener(view -> openDetails.run());
        return card;
    }
}

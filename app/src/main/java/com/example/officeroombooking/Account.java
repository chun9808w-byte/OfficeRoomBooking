package com.example.officeroombooking;

import org.json.JSONException;
import org.json.JSONObject;

/** Only non-credential fields leave the API worker. */
final class Account {
    final String username, firstName, lastName, email, contact, role, ownerId;

    Account(JSONObject user) throws JSONException {
        username = field(user, "username");
        firstName = field(user, "firstname");
        lastName = field(user, "lastname");
        email = field(user, "email");
        contact = field(user, "contact");
        role = field(user, "usertype");
        String id = field(user, "_id");
        if (!id.matches("[A-Za-z0-9_-]{1,100}") || !validUsername(username)) {
            throw new JSONException("Invalid user identifier");
        }
        // Reusing a deleted username must never expose its old bookings.
        ownerId = username + ":" + id;
    }

    static String field(JSONObject json, String key) throws JSONException {
        Object value = json.get(key);
        if (!(value instanceof String) || ((String) value).trim().isEmpty()) {
            throw new JSONException("Missing account field");
        }
        return (String) value;
    }

    static boolean validUsername(String name) {
        return name.matches("[A-Za-z0-9_][A-Za-z0-9._-]{0,63}");
    }

    static String displayOwner(String ownerId) {
        int separator = ownerId.indexOf(':');
        return separator < 0 ? ownerId : ownerId.substring(0, separator);
    }
}

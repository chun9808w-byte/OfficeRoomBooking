package com.example.officeroombooking;

import org.json.JSONException;
import org.json.JSONObject;

/** Public fixtures for the debug APK. Neither account can be edited or sent to the API. */
final class OfflineAccounts implements AccountDirectory {
    private final Account employee = fixture("employee", "Casey");
    private final Account manager = fixture("manager", "Morgan");

    private static Account fixture(String role, String firstName) {
        try {
            return new Account(new JSONObject()
                    .put("_id", "offline_" + role)
                    .put("username", "demo_" + role)
                    .put("firstname", firstName)
                    .put("lastname", "Demo")
                    .put("email", role + "@example.com")
                    .put("contact", "0000000000")
                    .put("usertype", role));
        } catch (JSONException invalidFixture) {
            throw new IllegalStateException(invalidFixture);
        }
    }

    boolean recognises(String username) {
        return employee.username.equals(username) || manager.username.equals(username);
    }

    boolean owns(Account account) {
        // An API response can never be either of these in-memory objects.
        return account == employee || account == manager;
    }

    @Override public Account authenticate(String username, String password) throws CourseworkApi.Failure {
        if (employee.username.equals(username) && "Rooms101".equals(password)) return employee;
        if (manager.username.equals(username) && "Rooms202".equals(password)) return manager;
        throw new CourseworkApi.Failure(R.string.api_credentials);
    }

    @Override public Account employeeForBooking(String username) throws CourseworkApi.Failure {
        if (employee.username.equals(username)) return employee;
        throw new CourseworkApi.Failure(R.string.demo_recipient);
    }
}

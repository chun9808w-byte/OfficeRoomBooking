package com.example.officeroombooking;

/** Sign-in and booking recipients must come from the same account directory. */
interface AccountDirectory {
    Account authenticate(String username, String password) throws CourseworkApi.Failure;
    Account employeeForBooking(String username) throws CourseworkApi.Failure;
}

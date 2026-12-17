package com.example.officeroombooking;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;

/** Synchronous REST calls for the API executor. Never log request or response bodies. */
final class CourseworkApi implements AccountDirectory {
    private static final String ROOT = "http://10.240.72.28/comp2000/coursework/";
    private static final String STUDENT = BuildConfig.STUDENT_ID;

    static final class Failure extends Exception {
        final int message;
        Failure(int message) { this.message = message; }
    }

    void checkConnection() throws Failure {
        JSONObject paths = request("GET", "openapi.json", null).optJSONObject("paths");
        if (paths == null || !paths.has("/read_user/{student_id}/{username}")
                || !paths.has("/create_user/{student_id}")
                || !paths.has("/update_user/{student_id}/{username}")
                || !paths.has("/delete_user/{student_id}/{username}")) {
            throw new Failure(R.string.api_invalid);
        }
    }

    @Override public Account authenticate(String username, String password) throws Failure {
        return read(username, password);
    }

    @Override public Account employeeForBooking(String username) throws Failure {
        Account account = read(username, null);
        if (!"employee".equals(account.role)) throw new Failure(R.string.api_employee_missing);
        return account;
    }

    private Account read(String username, String password) throws Failure {
        if (!Account.validUsername(username)) throw new Failure(R.string.api_username_invalid);
        try {
            JSONObject user = request("GET", "read_user/" + STUDENT + "/" + username, null)
                    .getJSONObject("user");
            Account account = new Account(user);
            if (!username.equals(account.username)) throw new Failure(R.string.api_invalid);
            if (password != null && (password.isEmpty()
                    || !CourseworkPassword.matches(password, Account.field(user, "password")))) {
                throw new Failure(R.string.api_credentials);
            }
            if (!"employee".equals(account.role) && !"manager".equals(account.role)) {
                throw new Failure(R.string.api_role);
            }
            return account;
        } catch (JSONException | GeneralSecurityException invalid) {
            throw new Failure(R.string.api_invalid);
        } catch (Failure error) {
            if (error.message == R.string.api_missing) {
                throw new Failure(password == null ? R.string.api_employee_missing : R.string.api_credentials);
            }
            throw error;
        }
    }

    private void verifyEmployee(Account current, String password) throws Failure {
        Account confirmed = authenticate(current.username, password);
        if (!"employee".equals(confirmed.role) || !confirmed.ownerId.equals(current.ownerId)) {
            throw new Failure(R.string.api_role);
        }
    }

    Account saveEmployee(Account current, String username, String first, String last,
                         String email, String contact, String password) throws Failure {
        if (!Account.validUsername(username)) throw new Failure(R.string.api_username_invalid);
        boolean create = current == null;
        if (!create) {
            if (!current.username.equals(username)) throw new Failure(R.string.api_role);
            verifyEmployee(current, password);
        }
        try {
            JSONObject body = new JSONObject()
                    .put("username", username).put("firstname", first).put("lastname", last)
                    .put("email", email).put("contact", contact).put("usertype", "employee")
                    .put("password", CourseworkPassword.encode(password));
            write(create ? "POST" : "PUT", create ? "create_user/" + STUDENT
                    : "update_user/" + STUDENT + "/" + username, body);
            Account result = authenticate(username, password);
            if (!"employee".equals(result.role) || (!create && !current.ownerId.equals(result.ownerId))
                    || !first.equals(result.firstName) || !last.equals(result.lastName)
                    || !email.equals(result.email) || !contact.equals(result.contact)) {
                throw new Failure(R.string.api_unverified);
            }
            return result;
        } catch (JSONException | GeneralSecurityException invalid) {
            throw new Failure(R.string.api_invalid);
        }
    }

    void deleteEmployee(Account current, String password) throws Failure {
        verifyEmployee(current, password);
        write("DELETE", "delete_user/" + STUDENT + "/" + current.username, null);
    }

    private void write(String method, String path, JSONObject body) throws Failure {
        JSONObject result = request(method, path, body);
        if (result.optString("message").isEmpty() || result.has("error") || result.has("detail")) {
            throw new Failure(R.string.api_unverified);
        }
    }

    private JSONObject request(String method, String path, JSONObject body) throws Failure {
        if (STUDENT.isEmpty()) throw new Failure(R.string.api_setup);
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(ROOT + path).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(7000);
            connection.setReadTimeout(10000);
            connection.setRequestMethod(method);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Cache-Control", "no-store");
            if (body != null) {
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(bytes);
                }
            }
            int status = connection.getResponseCode();
            if (status == 404) throw new Failure(R.string.api_missing);
            if (status == 409 || (status == 400 && "POST".equals(method))) {
                throw new Failure(R.string.api_duplicate);
            }
            if (status == 401 || status == 403) throw new Failure(R.string.api_credentials);
            if (status == 422 || status == 400) throw new Failure(R.string.api_validation);
            if (status < 200 || status >= 300) throw new Failure(R.string.api_server);
            try (InputStream stream = connection.getInputStream();
                 ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[4096];
                int count;
                while ((count = stream.read(chunk)) != -1) {
                    if (bytes.size() + count > 256 * 1024) throw new Failure(R.string.api_invalid);
                    bytes.write(chunk, 0, count);
                }
                return new JSONObject(bytes.toString("UTF-8"));
            }
        } catch (SocketTimeoutException timeout) {
            throw new Failure("GET".equals(method) ? R.string.api_timeout : R.string.api_unverified);
        } catch (IOException | SecurityException network) {
            throw new Failure("GET".equals(method) ? R.string.api_network : R.string.api_unverified);
        } catch (JSONException invalid) {
            throw new Failure(R.string.api_invalid);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}

package com.example.officeroombooking;

import android.content.Intent;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

public class EmployeeSignInActivity extends AccountScreen {
    private EditText username;
    private EditText password;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setup(R.layout.activity_employee_sign_in, R.id.employeeSignInPage);
        if (app.account != null) {
            openHome();
            return;
        }
        ViewCompat.setAccessibilityHeading(findViewById(R.id.employeeSignInTitle), true);
        username = findViewById(R.id.loginUsername);
        password = findViewById(R.id.loginPassword);
        password.setImeOptions(EditorInfo.IME_ACTION_DONE);
        password.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            signIn();
            return true;
        });
        findViewById(R.id.btnEmployeeSignIn).setOnClickListener(v -> signIn());
        findViewById(R.id.createEmployee).setOnClickListener(v -> {
            password.setText("");
            startActivity(new Intent(this, AccountEditorActivity.class));
        });
        findViewById(R.id.checkConnection).setOnClickListener(v -> {
            password.setText("");
            CourseworkApi service = app.api;
            runTask(R.id.checkConnection, () -> {
                service.checkConnection();
                return null;
            });
        });
        observeTask();
    }

    private void signIn() {
        if (task.busy) return;
        String name = username.getText().toString().trim();
        String secret = password.getText().toString();
        if (!Account.validUsername(name)) {
            username.setError(getString(R.string.api_username_invalid));
            username.requestFocus();
            return;
        }
        if (secret.isEmpty()) {
            password.setError(getString(R.string.api_enter_password));
            password.requestFocus();
            return;
        }
        password.setText("");
        WindowCompat.getInsetsController(getWindow(), username).hide(WindowInsetsCompat.Type.ime());
        AccountDirectory service = app.directoryForLogin(name);
        runTask(R.id.btnEmployeeSignIn, () -> service.authenticate(name, secret));
    }

    @Override void setBusy(boolean busy) {
        username.setEnabled(!busy);
        password.setEnabled(!busy);
        findViewById(R.id.btnEmployeeSignIn).setEnabled(!busy);
        findViewById(R.id.createEmployee).setEnabled(!busy);
        findViewById(R.id.checkConnection).setEnabled(!busy);
        if (busy) feedback(R.string.account_working, false);
    }

    @Override void success(ApiTask.Result result) {
        if (result.action == R.id.checkConnection) {
            feedback(R.string.api_connected, false);
        } else {
            app.account = result.account;
            openHome();
        }
    }

    private void openHome() {
        EmployeeSession session = new EmployeeSession(this);
        if (!session.isSignedIn() && !session.isManagerSignedIn()) {
            session.signOut();
            EmployeeNavigation.openSignIn(this);
            return;
        }
        startActivity(new Intent(this, session.isManagerSignedIn()
                ? ManagerReviewActivity.class : MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
}

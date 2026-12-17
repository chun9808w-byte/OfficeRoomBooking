package com.example.officeroombooking;

import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class AccountEditorActivity extends AccountScreen {
    static final String EDIT = "editProfile";
    private Account current;
    private EditText username, first, last, email, contact, password;
    private final OnBackPressedCallback waitForWrite = new OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() {
            Toast.makeText(AccountEditorActivity.this, R.string.api_busy, Toast.LENGTH_SHORT).show();
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setup(R.layout.activity_account_editor, R.id.accountPage);
        boolean edit = getIntent().getBooleanExtra(EDIT, false);
        current = app.account;
        if (app.inOfflineDemo() || (edit ? !new EmployeeSession(this).isSignedIn() : current != null)) {
            EmployeeNavigation.openSignIn(this);
            return;
        }
        getOnBackPressedDispatcher().addCallback(this, waitForWrite);
        MaterialToolbar toolbar = findViewById(R.id.accountToolbar);
        toolbar.setNavigationIcon(R.drawable.ic_room_back);
        toolbar.setNavigationContentDescription(android.R.string.cancel);
        toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        toolbar.setTitle(edit ? R.string.api_edit : R.string.api_create);
        username = findViewById(R.id.accountUsername);
        first = findViewById(R.id.accountFirst);
        last = findViewById(R.id.accountLast);
        email = findViewById(R.id.accountEmail);
        contact = findViewById(R.id.accountContact);
        password = findViewById(R.id.accountPassword);
        Button submit = findViewById(R.id.accountSubmit);
        submit.setText(edit ? R.string.api_save : R.string.api_create);
        submit.setOnClickListener(v -> save());
        Button delete = findViewById(R.id.accountDelete);
        delete.setVisibility(edit ? View.VISIBLE : View.GONE);
        if (edit) {
            ((TextView) findViewById(R.id.accountInfo)).setText(R.string.api_confirm);
            delete.setTextColor(0xffb3261e);
            delete.setOnClickListener(v -> confirmDeletion());
            if (state == null) {
                username.setText(current.username);
                first.setText(current.firstName);
                last.setText(current.lastName);
                email.setText(current.email);
                contact.setText(current.contact);
            }
        }
        observeTask();
    }

    private void invalid(EditText field, int message) {
        field.setError(getString(message));
        field.requestFocus();
    }

    private void save() {
        String name = username.getText().toString().trim();
        String given = first.getText().toString().trim();
        String family = last.getText().toString().trim();
        String address = email.getText().toString().trim();
        String phone = contact.getText().toString().trim();
        String secret = password.getText().toString();
        if (!Account.validUsername(name)) invalid(username, R.string.api_username_invalid);
        else if (app.directoryForLogin(name) != app.api) invalid(username, R.string.demo_reserved);
        else if (given.isEmpty()) invalid(first, R.string.api_required);
        else if (family.isEmpty()) invalid(last, R.string.api_required);
        else if (!Patterns.EMAIL_ADDRESS.matcher(address).matches()) invalid(email, R.string.api_email_error);
        else if (!phone.matches("[+]?[0-9]{7,15}")) invalid(contact, R.string.api_contact_error);
        else if (secret.trim().isEmpty()) invalid(password, R.string.api_enter_password);
        else if (current == null && secret.length() < 8) invalid(password, R.string.api_new_password);
        else {
            password.setText("");
            CourseworkApi service = app.api;
            Account owner = current;
            runTask(R.id.accountSubmit, () -> service.saveEmployee(owner, name, given,
                    family, address, phone, secret));
        }
    }

    private void confirmDeletion() {
        if (password.getText().length() == 0) {
            invalid(password, R.string.api_enter_password);
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.api_delete)
                .setMessage(getString(R.string.api_delete_prompt, current.username))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.api_delete, (dialog, which) -> {
                    String secret = password.getText().toString();
                    password.setText("");
                    Account owner = current;
                    BookingApplication application = app;
                    runTask(R.id.accountDelete, () -> {
                        SQLiteBookingStore store = new SQLiteBookingStore(application.getDatabaseHelper(),
                                RoomSelection.officeTimeZone());
                        if (!store.listForOwner(owner.ownerId, false).isEmpty()) {
                            throw new CourseworkApi.Failure(R.string.api_active);
                        }
                        application.api.deleteEmployee(owner, secret);
                        return null;
                    });
                }).show();
    }

    @Override void setBusy(boolean busy) {
        waitForWrite.setEnabled(busy);
        username.setEnabled(!busy && current == null);
        for (View v : new View[]{first, last, email, contact, password,
                findViewById(R.id.accountSubmit), findViewById(R.id.accountDelete)}) {
            v.setEnabled(!busy);
        }
        if (busy) {
            WindowCompat.getInsetsController(getWindow(), password).hide(WindowInsetsCompat.Type.ime());
            feedback(R.string.api_busy, false);
        }
    }

    @Override void success(ApiTask.Result result) {
        if (result.action == R.id.accountDelete) {
            new EmployeeSession(this).signOut();
            Toast.makeText(this, R.string.api_deleted, Toast.LENGTH_LONG).show();
            EmployeeNavigation.openSignIn(this);
        } else {
            if (current != null) app.account = result.account;
            Toast.makeText(this, current == null ? R.string.api_created : R.string.api_updated,
                    Toast.LENGTH_LONG).show();
            finish();
        }
    }
}

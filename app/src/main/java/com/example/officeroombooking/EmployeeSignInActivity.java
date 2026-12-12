package com.example.officeroombooking;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.LinearLayout;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

public class EmployeeSignInActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EmployeeSession session = new EmployeeSession(this);
        if (session.isManagerSignedIn()) {
            openHome(ManagerReviewActivity.class);
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_employee_sign_in);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.employeeSignInPage), (view, insets) -> {
            Insets safeArea = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safeArea.left, safeArea.top, safeArea.right, safeArea.bottom);
            return insets;
        });
        ViewCompat.setAccessibilityHeading(findViewById(R.id.employeeSignInTitle), true);
        findViewById(R.id.btnEmployeeSignIn).setOnClickListener(button -> {
            button.setEnabled(false);
            session.signIn();
            openHome(MainActivity.class);
        });

        View manager = findViewById(R.id.btnManagerDemoSignIn);
        if (session.isManagerDemoAvailable()) {
            manager.setVisibility(View.VISIBLE);
            manager.setOnClickListener(view -> showManagerSignIn(session));
        }
    }

    private void showManagerSignIn(EmployeeSession session) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(
                new ContextThemeWrapper(this, R.style.Theme_OfficeRoomBooking_Manager));
        LinearLayout fields = new LinearLayout(builder.getContext());
        fields.setOrientation(LinearLayout.VERTICAL);
        int spacing = Math.round(24 * getResources().getDisplayMetrics().density);
        fields.setPadding(spacing, spacing / 2, spacing, 0);
        TextInputEditText username = addInput(fields, R.string.manager_demo_username,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        TextInputEditText code = addInput(fields, R.string.manager_demo_code,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        TextInputLayout codeLayout = (TextInputLayout) fields.getChildAt(1);

        AlertDialog dialog = builder
                .setTitle(R.string.manager_demo_sign_in)
                .setMessage(R.string.manager_demo_sign_in_info)
                .setView(fields)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.manager_sign_in_action, null)
                .create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(button -> {
                    String enteredUser = String.valueOf(username.getText());
                    String enteredCode = String.valueOf(code.getText());
                    if (!session.signInAsDemoManager(enteredUser, enteredCode)) {
                        codeLayout.setError(getString(R.string.manager_demo_credentials_error));
                        return;
                    }
                    dialog.dismiss();
                    openHome(ManagerReviewActivity.class);
                }));
        dialog.show();
    }

    private TextInputEditText addInput(LinearLayout parent, int hint, int inputType) {
        TextInputLayout container = new TextInputLayout(parent.getContext());
        container.setHint(getString(hint));
        TextInputEditText input = new TextInputEditText(container.getContext());
        input.setSingleLine(true);
        input.setInputType(inputType);
        input.setSaveEnabled(false);
        container.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        parent.addView(container, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return input;
    }

    private void openHome(Class<?> destination) {
        Intent intent = new Intent(this, destination);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}

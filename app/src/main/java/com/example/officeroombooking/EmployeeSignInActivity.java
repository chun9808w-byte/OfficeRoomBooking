package com.example.officeroombooking;

import android.content.Intent;
import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class EmployeeSignInActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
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
            new EmployeeSession(this).signIn();
            Intent rooms = new Intent(this, MainActivity.class);
            rooms.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(rooms);
            finish();
        });
    }
}

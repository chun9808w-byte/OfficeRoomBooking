package com.example.officeroombooking;

import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

public class EmployeeProfileActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_employee_profile);
        EmployeeNavigation.bind(this, R.id.employeeProfilePage, R.id.navProfile);

        EmployeeSession session = new EmployeeSession(this);
        findViewById(R.id.btnEmployeeSignOut).setOnClickListener(view -> {
            session.signOut();
            EmployeeNavigation.openSignIn(this);
        });
    }
}

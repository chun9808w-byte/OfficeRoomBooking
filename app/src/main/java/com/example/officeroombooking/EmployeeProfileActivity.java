package com.example.officeroombooking;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

public class EmployeeProfileActivity extends AppCompatActivity {
    private EmployeeSession session;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        session = new EmployeeSession(this);
        if (!session.isSignedIn()) {
            EmployeeNavigation.openSignIn(this);
            return;
        }
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_employee_profile);
        EmployeeNavigation.bind(this, R.id.employeeProfilePage, R.id.navProfile);
        if (((BookingApplication) getApplication()).inOfflineDemo()) {
            findViewById(R.id.editProfile).setVisibility(View.GONE);
            ((TextView) findViewById(R.id.profileSource)).setText(R.string.demo_profile_source);
        } else {
            findViewById(R.id.editProfile).setOnClickListener(v -> startActivity(
                    new Intent(this, AccountEditorActivity.class).putExtra(AccountEditorActivity.EDIT, true)));
        }
        findViewById(R.id.btnEmployeeSignOut).setOnClickListener(view -> {
            session.signOut();
            EmployeeNavigation.openSignIn(this);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!session.isSignedIn()) {
            finish();
            return;
        }
        Account user = ((BookingApplication) getApplication()).account;
        ((TextView) findViewById(R.id.profileName)).setText(
                getString(R.string.api_profile_name, user.firstName, user.lastName));
        ((TextView) findViewById(R.id.profileRole)).setText(
                getString(R.string.api_profile_info, user.username));
        ((TextView) findViewById(R.id.profileContact)).setText(
                getString(R.string.api_profile_contact, user.email, user.contact));
    }
}

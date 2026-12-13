package com.example.officeroombooking;

import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;

abstract class AccountScreen extends AppCompatActivity {
    BookingApplication app;
    ApiTask task;

    void setup(int layout, int root) {
        app = (BookingApplication) getApplication();
        task = new ViewModelProvider(this).get(ApiTask.class);
        EdgeToEdge.enable(this);
        setContentView(layout);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(root), (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
    }

    void observeTask() {
        setBusy(task.busy);
        task.result.observe(this, result -> {
            if (result == null) return;
            task.consumed();
            setBusy(false);
            if (result.error != 0) {
                feedback(result.error, true);
            } else {
                success(result);
            }
        });
    }

    void runTask(int action, ApiTask.Work work) {
        setBusy(true);
        task.start(app, action, work);
    }

    void feedback(int message, boolean error) {
        TextView status = findViewById(R.id.apiFeedback);
        status.setText(message);
        status.setTextColor(error ? 0xffb3261e : getColor(R.color.booking_confirmed_text));
        status.setVisibility(View.VISIBLE);
    }

    abstract void setBusy(boolean busy);
    abstract void success(ApiTask.Result result);
}

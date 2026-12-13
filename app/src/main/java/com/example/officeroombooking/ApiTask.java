package com.example.officeroombooking;

import android.database.sqlite.SQLiteException;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

/** Keeps in-flight account work across rotation without retaining the activity. */
public final class ApiTask extends ViewModel {
    interface Work {
        Account run() throws CourseworkApi.Failure;
    }

    static final class Result {
        final Account account;
        final int error;
        final int action;
        Result(int action, Account account, int error) {
            this.action = action;
            this.account = account;
            this.error = error;
        }
    }

    final MutableLiveData<Result> result = new MutableLiveData<>();
    boolean busy;

    void start(BookingApplication app, int action, Work work) {
        if (busy) return;
        busy = true;
        app.apiExecutor.execute(() -> {
            try {
                result.postValue(new Result(action, work.run(), 0));
            } catch (CourseworkApi.Failure failure) {
                result.postValue(new Result(action, null, failure.message));
            } catch (SQLiteException failure) {
                result.postValue(new Result(action, null, R.string.api_local_failure));
            }
        });
    }

    void consumed() {
        busy = false;
        result.setValue(null);
    }
}

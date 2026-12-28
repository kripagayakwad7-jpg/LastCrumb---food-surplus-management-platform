package com.lastcrumb.android.data.session;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/**
 * Process-wide signal fired when an authenticated API call returns HTTP 401.
 */
public class SessionManager {

    private static final SessionManager INSTANCE = new SessionManager();

    private final MutableLiveData<Boolean> sessionExpired = new MutableLiveData<>(false);

    private SessionManager() {
    }

    public static SessionManager getInstance() {
        return INSTANCE;
    }

    public LiveData<Boolean> getSessionExpired() {
        return sessionExpired;
    }

    public void notifySessionExpired() {
        sessionExpired.postValue(true);
    }

    public void consumeSessionExpired() {
        sessionExpired.setValue(false);
    }
}

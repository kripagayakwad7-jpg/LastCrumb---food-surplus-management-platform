package com.lastcrumb.android.ui.login;

import android.util.Patterns;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.lastcrumb.android.data.model.UserRole;
import com.lastcrumb.android.data.repository.AuthRepository;

public class LoginViewModel extends ViewModel {

    public static class LoginUiState {
        public final boolean loading;
        public final UserRole authenticatedRole;
        public final String errorMessage;

        public LoginUiState(boolean loading, UserRole authenticatedRole, String errorMessage) {
            this.loading = loading;
            this.authenticatedRole = authenticatedRole;
            this.errorMessage = errorMessage;
        }
    }

    private final AuthRepository authRepository;
    private final MutableLiveData<LoginUiState> uiState =
            new MutableLiveData<>(new LoginUiState(false, null, null));

    public LoginViewModel(AuthRepository authRepository) {
        this.authRepository = authRepository;
    }

    public LiveData<LoginUiState> getUiState() {
        return uiState;
    }

    public void checkExistingSession() {
        if (authRepository.hasValidSession()) {
            UserRole savedRole = authRepository.getSavedRole();
            if (savedRole != null) {
                uiState.setValue(new LoginUiState(false, savedRole, null));
            }
        }
    }

    public void login(String email, String password) {
        String trimmedEmail = email == null ? "" : email.trim();
        if (trimmedEmail.isEmpty() || !isValidEmail(trimmedEmail)) {
            uiState.setValue(new LoginUiState(false, null, "Enter a valid email address"));
            return;
        }
        if (password == null || password.isEmpty()) {
            uiState.setValue(new LoginUiState(false, null, "Enter your password"));
            return;
        }

        uiState.setValue(new LoginUiState(true, null, null));
        authRepository.login(trimmedEmail, password, new AuthRepository.LoginCallback() {
            @Override
            public void onSuccess(UserRole role, String savedEmail) {
                uiState.postValue(new LoginUiState(false, role, null));
            }

            @Override
            public void onError(String message) {
                uiState.postValue(new LoginUiState(false, null, message));
            }
        });
    }

    protected boolean isValidEmail(String email) {
        return Patterns.EMAIL_ADDRESS.matcher(email).matches();
    }
}

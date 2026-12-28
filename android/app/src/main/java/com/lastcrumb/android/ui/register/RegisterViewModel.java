package com.lastcrumb.android.ui.register;

import android.util.Patterns;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.lastcrumb.android.data.model.UserRole;
import com.lastcrumb.android.data.repository.AuthRepository;

public class RegisterViewModel extends ViewModel {

    public static class RegisterUiState {
        public final boolean loading;
        public final UserRole authenticatedRole;
        public final String errorMessage;

        public RegisterUiState(boolean loading, UserRole authenticatedRole, String errorMessage) {
            this.loading = loading;
            this.authenticatedRole = authenticatedRole;
            this.errorMessage = errorMessage;
        }
    }

    private final AuthRepository authRepository;
    private final MutableLiveData<RegisterUiState> uiState =
            new MutableLiveData<>(new RegisterUiState(false, null, null));

    public RegisterViewModel(AuthRepository authRepository) {
        this.authRepository = authRepository;
    }

    public LiveData<RegisterUiState> getUiState() {
        return uiState;
    }

    public void register(String email, String password, String phone, UserRole role) {
        String trimmedEmail = email == null ? "" : email.trim();
        if (role != UserRole.CUSTOMER && role != UserRole.RESTAURANT) {
            uiState.setValue(new RegisterUiState(false, null, "Choose Customer or Restaurant"));
            return;
        }
        if (trimmedEmail.isEmpty() || !isValidEmail(trimmedEmail)) {
            uiState.setValue(new RegisterUiState(false, null, "Enter a valid email address"));
            return;
        }
        if (password == null || password.length() < 8 || password.length() > 72) {
            uiState.setValue(new RegisterUiState(false, null, "Password must be 8 to 72 characters"));
            return;
        }

        uiState.setValue(new RegisterUiState(true, null, null));
        authRepository.register(trimmedEmail, password, phone, role, new AuthRepository.AuthCallback() {
            @Override
            public void onSuccess(UserRole savedRole, String savedEmail) {
                uiState.postValue(new RegisterUiState(false, savedRole, null));
            }

            @Override
            public void onError(String message) {
                uiState.postValue(new RegisterUiState(false, null, message));
            }
        });
    }

    protected boolean isValidEmail(String email) {
        return Patterns.EMAIL_ADDRESS.matcher(email).matches();
    }
}

package com.lastcrumb.android.ui.home;

import android.os.Bundle;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import com.lastcrumb.android.data.network.ApiClient;
import com.lastcrumb.android.data.repository.AuthRepository;
import com.lastcrumb.android.data.session.SessionManager;
import com.lastcrumb.android.data.storage.KeystoreTokenStorage;
import com.lastcrumb.android.data.storage.TokenStorage;
import com.lastcrumb.android.databinding.ActivityRoleHomeBinding;
import com.lastcrumb.android.ui.navigation.RoleNavigator;

public abstract class BaseRoleHomeActivity extends AppCompatActivity {

    @StringRes
    protected abstract int titleRes();

    @StringRes
    protected abstract int bodyRes();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityRoleHomeBinding binding = ActivityRoleHomeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        TokenStorage tokenStorage = new KeystoreTokenStorage(this);
        if (!tokenStorage.hasValidSession(System.currentTimeMillis())) {
            tokenStorage.clear();
            RoleNavigator.navigateToLogin(this, true);
            return;
        }

        SessionManager sessionManager = SessionManager.getInstance();
        sessionManager.getSessionExpired().observe(this, expired -> {
            if (Boolean.TRUE.equals(expired)) {
                sessionManager.consumeSessionExpired();
                RoleNavigator.navigateToLogin(this, true);
            }
        });

        AuthRepository authRepository = new AuthRepository(ApiClient.createAuthApi(tokenStorage), tokenStorage);
        authRepository.verifySessionInBackground();

        binding.tvRoleTitle.setText(titleRes());
        binding.tvRoleBody.setText(bodyRes());
        String email = tokenStorage.getEmail();
        binding.tvUserEmail.setText(email == null ? "" : email);

        binding.btnSignOut.setOnClickListener(v -> {
            tokenStorage.clear();
            RoleNavigator.navigateToLogin(this);
        });
    }
}

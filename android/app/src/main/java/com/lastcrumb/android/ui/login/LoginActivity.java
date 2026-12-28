package com.lastcrumb.android.ui.login;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.lastcrumb.android.R;
import com.lastcrumb.android.data.network.ApiClient;
import com.lastcrumb.android.data.repository.AuthRepository;
import com.lastcrumb.android.data.storage.KeystoreTokenStorage;
import com.lastcrumb.android.data.storage.TokenStorage;
import com.lastcrumb.android.databinding.ActivityLoginBinding;
import com.lastcrumb.android.ui.navigation.RoleNavigator;
import com.lastcrumb.android.ui.register.RegisterActivity;

public class LoginActivity extends AppCompatActivity {

    private ActivityLoginBinding binding;
    private LoginViewModel viewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        TokenStorage tokenStorage = new KeystoreTokenStorage(this);
        AuthRepository authRepository = new AuthRepository(ApiClient.createAuthApi(tokenStorage), tokenStorage);
        viewModel = new ViewModelProvider(this, new LoginViewModelFactory(authRepository))
                .get(LoginViewModel.class);

        boolean sessionExpired = getIntent().getBooleanExtra(RoleNavigator.EXTRA_SESSION_EXPIRED, false);
        if (sessionExpired) {
            binding.tvError.setText(R.string.session_expired_message);
            binding.tvError.setVisibility(View.VISIBLE);
        }

        viewModel.getUiState().observe(this, state -> {
            binding.progressBar.setVisibility(state.loading ? View.VISIBLE : View.GONE);
            binding.btnSignIn.setEnabled(!state.loading);
            binding.btnCreateAccount.setEnabled(!state.loading);

            if (state.errorMessage != null) {
                binding.tvError.setText(state.errorMessage);
                binding.tvError.setVisibility(View.VISIBLE);
            } else if (!sessionExpired || state.loading) {
                binding.tvError.setVisibility(View.GONE);
            }

            if (state.authenticatedRole != null) {
                RoleNavigator.navigateToHome(this, state.authenticatedRole);
            }
        });

        binding.btnSignIn.setOnClickListener(v -> {
            String email = binding.etEmail.getText() == null ? "" : binding.etEmail.getText().toString();
            String password = binding.etPassword.getText() == null ? "" : binding.etPassword.getText().toString();
            viewModel.login(email, password);
        });

        binding.btnCreateAccount.setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class)));

        if (!sessionExpired) {
            viewModel.checkExistingSession();
        }
    }
}

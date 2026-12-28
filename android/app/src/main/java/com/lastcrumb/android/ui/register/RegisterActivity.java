package com.lastcrumb.android.ui.register;

import android.os.Bundle;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.lastcrumb.android.R;
import com.lastcrumb.android.data.model.UserRole;
import com.lastcrumb.android.data.network.ApiClient;
import com.lastcrumb.android.data.repository.AuthRepository;
import com.lastcrumb.android.data.storage.KeystoreTokenStorage;
import com.lastcrumb.android.data.storage.TokenStorage;
import com.lastcrumb.android.databinding.ActivityRegisterBinding;
import com.lastcrumb.android.ui.navigation.RoleNavigator;

public class RegisterActivity extends AppCompatActivity {

    private ActivityRegisterBinding binding;
    private RegisterViewModel viewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRegisterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        TokenStorage tokenStorage = new KeystoreTokenStorage(this);
        AuthRepository authRepository = new AuthRepository(ApiClient.createAuthApi(tokenStorage), tokenStorage);
        viewModel = new ViewModelProvider(this, new RegisterViewModelFactory(authRepository))
                .get(RegisterViewModel.class);

        viewModel.getUiState().observe(this, state -> {
            binding.progressBar.setVisibility(state.loading ? View.VISIBLE : View.GONE);
            binding.btnRegister.setEnabled(!state.loading);
            binding.btnBackToLogin.setEnabled(!state.loading);

            if (state.errorMessage != null) {
                binding.tvError.setText(state.errorMessage);
                binding.tvError.setVisibility(View.VISIBLE);
            } else {
                binding.tvError.setVisibility(View.GONE);
            }

            if (state.authenticatedRole != null) {
                RoleNavigator.navigateToHome(this, state.authenticatedRole);
            }
        });

        binding.btnRegister.setOnClickListener(v -> {
            String email = binding.etEmail.getText() == null ? "" : binding.etEmail.getText().toString();
            String password = binding.etPassword.getText() == null ? "" : binding.etPassword.getText().toString();
            String phone = binding.etPhone.getText() == null ? "" : binding.etPhone.getText().toString();
            UserRole role = binding.rgRole.getCheckedRadioButtonId() == R.id.rbRestaurant
                    ? UserRole.RESTAURANT
                    : UserRole.CUSTOMER;
            viewModel.register(email, password, phone, role);
        });

        binding.btnBackToLogin.setOnClickListener(v -> finish());
    }
}

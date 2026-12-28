package com.lastcrumb.android.ui.home;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.lastcrumb.android.data.network.ApiClient;
import com.lastcrumb.android.data.repository.ListingRepository;
import com.lastcrumb.android.data.session.SessionManager;
import com.lastcrumb.android.data.storage.KeystoreTokenStorage;
import com.lastcrumb.android.data.storage.TokenStorage;
import com.lastcrumb.android.databinding.ActivityCustomerHomeBinding;
import com.lastcrumb.android.ui.navigation.RoleNavigator;

public class CustomerHomeActivity extends AppCompatActivity {

    private ActivityCustomerHomeBinding binding;
    private CustomerHomeViewModel viewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCustomerHomeBinding.inflate(getLayoutInflater());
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

        ListingAdapter adapter = new ListingAdapter(listing ->
                Toast.makeText(
                        this,
                        listing.title + " — detail & reserve coming in Step 3",
                        Toast.LENGTH_SHORT).show());

        binding.rvListings.setLayoutManager(new LinearLayoutManager(this));
        binding.rvListings.setAdapter(adapter);

        ListingRepository repository = new ListingRepository(ApiClient.createListingApi(tokenStorage));
        viewModel = new ViewModelProvider(this, new CustomerHomeViewModelFactory(repository))
                .get(CustomerHomeViewModel.class);

        viewModel.getUiState().observe(this, state -> {
            binding.progressBar.setVisibility(state.loading ? View.VISIBLE : View.GONE);
            binding.layoutEmpty.setVisibility(state.isEmpty() ? View.VISIBLE : View.GONE);
            binding.layoutError.setVisibility(state.errorMessage != null ? View.VISIBLE : View.GONE);

            boolean showList = !state.loading && state.errorMessage == null && !state.isEmpty();
            binding.rvListings.setVisibility(showList ? View.VISIBLE : View.GONE);

            if (state.errorMessage != null) {
                binding.tvErrorMessage.setText(state.errorMessage);
            }
            if (showList) {
                adapter.submitList(state.listings);
            }
        });

        binding.btnRefresh.setOnClickListener(v -> viewModel.loadListings());
        binding.btnRetry.setOnClickListener(v -> viewModel.loadListings());
        binding.btnSignOut.setOnClickListener(v -> {
            tokenStorage.clear();
            RoleNavigator.navigateToLogin(this);
        });

        viewModel.loadListings();
    }
}

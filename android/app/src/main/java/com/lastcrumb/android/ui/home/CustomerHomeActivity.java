package com.lastcrumb.android.ui.home;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.lastcrumb.android.data.network.ApiClient;
import com.lastcrumb.android.data.repository.ReservationRepository;
import com.lastcrumb.android.data.repository.RestaurantRepository;
import com.lastcrumb.android.data.session.SessionManager;
import com.lastcrumb.android.data.storage.KeystoreTokenStorage;
import com.lastcrumb.android.data.storage.TokenStorage;
import com.lastcrumb.android.databinding.ActivityCustomerHomeBinding;
import com.lastcrumb.android.ui.common.CartBarController;
import com.lastcrumb.android.ui.navigation.RoleNavigator;
import com.lastcrumb.android.ui.order.MyOrderActivity;

public class CustomerHomeActivity extends AppCompatActivity {

    private ActivityCustomerHomeBinding binding;
    private CustomerHomeViewModel viewModel;
    private CartBarController cartBarController;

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

        RestaurantAdapter adapter = new RestaurantAdapter(restaurant -> {
            Intent intent = new Intent(this, RestaurantMenuActivity.class);
            intent.putExtra(RestaurantMenuActivity.EXTRA_RESTAURANT_ID, restaurant.id);
            intent.putExtra(RestaurantMenuActivity.EXTRA_RESTAURANT_NAME, restaurant.name);
            intent.putExtra(RestaurantMenuActivity.EXTRA_RESTAURANT_ADDRESS, restaurant.address);
            intent.putExtra(
                    RestaurantMenuActivity.EXTRA_AVAILABILITY_STATUS,
                    restaurant.availabilityStatus == null ? "CLOSED" : restaurant.availabilityStatus.name());
            startActivity(intent);
        });

        binding.rvListings.setLayoutManager(new LinearLayoutManager(this));
        binding.rvListings.setAdapter(adapter);

        RestaurantRepository repository = new RestaurantRepository(ApiClient.createRestaurantApi(tokenStorage));
        viewModel = new ViewModelProvider(this, new CustomerHomeViewModelFactory(repository))
                .get(CustomerHomeViewModel.class);

        ReservationRepository reservationRepo =
                new ReservationRepository(ApiClient.createReservationApi(tokenStorage));
        cartBarController = new CartBarController(this, reservationRepo, binding.cartBar.getRoot());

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
                adapter.submitList(state.restaurants);
            }
        });

        binding.btnMyOrder.setOnClickListener(v ->
                startActivity(new Intent(this, MyOrderActivity.class)));
        binding.btnRefresh.setOnClickListener(v -> {
            viewModel.loadRestaurants();
            cartBarController.refresh();
        });
        binding.btnRetry.setOnClickListener(v -> viewModel.loadRestaurants());
        binding.btnSignOut.setOnClickListener(v -> {
            tokenStorage.clear();
            RoleNavigator.navigateToLogin(this);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.loadRestaurants();
        }
        if (cartBarController != null) {
            cartBarController.refresh();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (cartBarController != null) {
            cartBarController.stop();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cartBarController != null) {
            cartBarController.stop();
        }
    }
}

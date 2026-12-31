package com.lastcrumb.android.ui.home;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.lastcrumb.android.R;
import com.lastcrumb.android.data.model.AvailabilityStatus;
import com.lastcrumb.android.data.network.ApiClient;
import com.lastcrumb.android.data.repository.ReservationRepository;
import com.lastcrumb.android.data.repository.RestaurantRepository;
import com.lastcrumb.android.data.session.SessionManager;
import com.lastcrumb.android.data.storage.KeystoreTokenStorage;
import com.lastcrumb.android.data.storage.TokenStorage;
import com.lastcrumb.android.databinding.ActivityRestaurantMenuBinding;
import com.lastcrumb.android.ui.common.CartBarController;
import com.lastcrumb.android.ui.detail.FoodDetailActivity;
import com.lastcrumb.android.ui.navigation.RoleNavigator;

public class RestaurantMenuActivity extends AppCompatActivity {

    public static final String EXTRA_RESTAURANT_ID = "extra_restaurant_id";
    public static final String EXTRA_RESTAURANT_NAME = "extra_restaurant_name";
    public static final String EXTRA_RESTAURANT_ADDRESS = "extra_restaurant_address";
    public static final String EXTRA_AVAILABILITY_STATUS = "extra_availability_status";

    private RestaurantMenuViewModel viewModel;
    private CartBarController cartBarController;
    private long restaurantId = -1L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityRestaurantMenuBinding binding = ActivityRestaurantMenuBinding.inflate(getLayoutInflater());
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

        restaurantId = getIntent().getLongExtra(EXTRA_RESTAURANT_ID, -1L);
        String name = getIntent().getStringExtra(EXTRA_RESTAURANT_NAME);
        String address = getIntent().getStringExtra(EXTRA_RESTAURANT_ADDRESS);
        AvailabilityStatus status = parseStatus(getIntent().getStringExtra(EXTRA_AVAILABILITY_STATUS));

        binding.tvRestaurantName.setText(name == null ? "" : name);
        binding.tvRestaurantAddress.setText(address == null ? "" : address);
        styleStatusBadge(binding, status);
        binding.btnBack.setOnClickListener(v -> finish());

        boolean isClosed = status == AvailabilityStatus.CLOSED;
        ListingAdapter adapter = new ListingAdapter(
                listing -> {
                    Intent intent = new Intent(this, FoodDetailActivity.class);
                    intent.putExtra(FoodDetailActivity.EXTRA_LISTING_ID, listing.id);
                    intent.putExtra(FoodDetailActivity.EXTRA_TITLE, listing.title);
                    intent.putExtra(
                            FoodDetailActivity.EXTRA_RESTAURANT_NAME,
                            listing.restaurantName != null ? listing.restaurantName : name);
                    intent.putExtra(FoodDetailActivity.EXTRA_ALLERGENS, listing.allergens);
                    intent.putExtra(
                            FoodDetailActivity.EXTRA_PRICE,
                            listing.price == null ? "0" : listing.price.toPlainString());
                    intent.putExtra(FoodDetailActivity.EXTRA_AVAILABLE_QTY, listing.availableQty);
                    intent.putExtra(FoodDetailActivity.EXTRA_PREPARED_AT, listing.preparedAt);
                    intent.putExtra(FoodDetailActivity.EXTRA_PICKUP_DEADLINE, listing.pickupDeadline);
                    startActivity(intent);
                },
                isClosed);

        binding.rvMenu.setLayoutManager(new LinearLayoutManager(this));
        binding.rvMenu.setAdapter(adapter);

        RestaurantRepository repository = new RestaurantRepository(ApiClient.createRestaurantApi(tokenStorage));
        viewModel = new ViewModelProvider(
                this, new RestaurantMenuViewModelFactory(repository)).get(RestaurantMenuViewModel.class);

        ReservationRepository reservationRepo =
                new ReservationRepository(ApiClient.createReservationApi(tokenStorage));
        cartBarController = new CartBarController(this, reservationRepo, binding.cartBar.getRoot());

        viewModel.getUiState().observe(this, state -> {
            binding.progressBar.setVisibility(state.loading ? View.VISIBLE : View.GONE);
            binding.layoutEmpty.setVisibility(state.isEmpty() ? View.VISIBLE : View.GONE);
            binding.layoutError.setVisibility(state.errorMessage != null ? View.VISIBLE : View.GONE);

            boolean showList = !state.loading && state.errorMessage == null && !state.isEmpty();
            binding.rvMenu.setVisibility(showList ? View.VISIBLE : View.GONE);

            if (state.errorMessage != null) {
                binding.tvErrorMessage.setText(state.errorMessage);
            }
            if (showList) {
                adapter.submitList(state.items);
            }
        });

        binding.btnRetry.setOnClickListener(v -> viewModel.loadMenu(restaurantId));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.loadMenu(restaurantId);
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

    private AvailabilityStatus parseStatus(String raw) {
        if (raw == null) {
            return AvailabilityStatus.CLOSED;
        }
        try {
            return AvailabilityStatus.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            return AvailabilityStatus.CLOSED;
        }
    }

    private void styleStatusBadge(ActivityRestaurantMenuBinding binding, AvailabilityStatus status) {
        if (status == AvailabilityStatus.OPEN) {
            binding.tvStatusBadge.setText(R.string.status_open);
            binding.tvStatusBadge.setBackgroundColor(ContextCompat.getColor(this, R.color.lc_blush));
            binding.tvStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.lc_terracotta));
        } else {
            binding.tvStatusBadge.setText(status == AvailabilityStatus.CLOSED
                    ? R.string.status_closed
                    : R.string.status_sold_out);
            binding.tvStatusBadge.setBackgroundColor(
                    ContextCompat.getColor(this, R.color.lc_surface_variant));
            binding.tvStatusBadge.setTextColor(
                    ContextCompat.getColor(this, R.color.lc_text_secondary));
        }
    }
}

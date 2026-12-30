package com.lastcrumb.android.ui.detail;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.lastcrumb.android.R;
import com.lastcrumb.android.data.network.ApiClient;
import com.lastcrumb.android.data.repository.ReservationRepository;
import com.lastcrumb.android.data.session.SessionManager;
import com.lastcrumb.android.data.storage.KeystoreTokenStorage;
import com.lastcrumb.android.data.storage.TokenStorage;
import com.lastcrumb.android.databinding.ActivityFoodDetailBinding;
import com.lastcrumb.android.ui.common.FoodPhotoResolver;
import com.lastcrumb.android.ui.navigation.RoleNavigator;
import com.lastcrumb.android.ui.order.MyOrderActivity;
import java.math.BigDecimal;

public class FoodDetailActivity extends AppCompatActivity {

    public static final String EXTRA_LISTING_ID = "extra_listing_id";
    public static final String EXTRA_TITLE = "extra_title";
    public static final String EXTRA_RESTAURANT_NAME = "extra_restaurant_name";
    public static final String EXTRA_ALLERGENS = "extra_allergens";
    public static final String EXTRA_PRICE = "extra_price";
    public static final String EXTRA_AVAILABLE_QTY = "extra_available_qty";
    public static final String EXTRA_PREPARED_AT = "extra_prepared_at";
    public static final String EXTRA_PICKUP_DEADLINE = "extra_pickup_deadline";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityFoodDetailBinding binding = ActivityFoodDetailBinding.inflate(getLayoutInflater());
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

        long listingId = getIntent().getLongExtra(EXTRA_LISTING_ID, -1L);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        String restaurantName = getIntent().getStringExtra(EXTRA_RESTAURANT_NAME);
        String allergens = getIntent().getStringExtra(EXTRA_ALLERGENS);
        String priceRaw = getIntent().getStringExtra(EXTRA_PRICE);
        BigDecimal unitPrice = parsePrice(priceRaw);
        int availableQty = Math.max(1, getIntent().getIntExtra(EXTRA_AVAILABLE_QTY, 1));
        String preparedAt = getIntent().getStringExtra(EXTRA_PREPARED_AT);
        String pickupDeadline = getIntent().getStringExtra(EXTRA_PICKUP_DEADLINE);

        binding.ivHero.setImageResource(FoodPhotoResolver.imageFor(title, listingId));
        binding.tvTitle.setText(title == null ? "" : title);
        binding.tvRestaurant.setText(restaurantName == null ? "" : restaurantName);
        String beforeTime = FoodPhotoResolver.formatTime(pickupDeadline);
        binding.tvPickupBanner.setText(beforeTime.isEmpty()
                ? availableQty + " left"
                : availableQty + " left · collect before " + beforeTime);
        binding.tvPrepared.setText(FoodPhotoResolver.formatTime(preparedAt));
        binding.tvAllergens.setText(allergens == null || allergens.isBlank()
                ? getString(R.string.detail_allergens_unknown)
                : allergens);
        binding.btnBack.setOnClickListener(v -> finish());

        ReservationRepository repository =
                new ReservationRepository(ApiClient.createReservationApi(tokenStorage));
        FoodDetailViewModel viewModel = new ViewModelProvider(
                this, new FoodDetailViewModelFactory(repository, listingId, availableQty))
                .get(FoodDetailViewModel.class);

        viewModel.getUiState().observe(this, state -> {
            binding.tvQty.setText(String.valueOf(state.qty));
            BigDecimal total = unitPrice.multiply(BigDecimal.valueOf(state.qty));
            binding.btnReserve.setText("Reserve · " + FoodPhotoResolver.formatInr(total));

            binding.btnReserve.setEnabled(!state.loading);
            binding.btnMinus.setEnabled(!state.loading && state.qty > 1);
            binding.btnPlus.setEnabled(!state.loading && state.qty < availableQty);
            binding.progressBar.setVisibility(state.loading ? View.VISIBLE : View.GONE);

            if (state.errorMessage != null) {
                binding.tvError.setText(state.errorMessage);
                binding.tvError.setVisibility(View.VISIBLE);
            } else {
                binding.tvError.setVisibility(View.GONE);
            }

            if (state.createdReservation != null) {
                Intent intent = new Intent(this, MyOrderActivity.class);
                startActivity(intent);
                finish();
            }
        });

        binding.btnMinus.setOnClickListener(v -> viewModel.decrementQty());
        binding.btnPlus.setOnClickListener(v -> viewModel.incrementQty());
        binding.btnReserve.setOnClickListener(v -> viewModel.reserve());
    }

    private BigDecimal parsePrice(String raw) {
        if (raw == null || raw.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(raw);
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }
}

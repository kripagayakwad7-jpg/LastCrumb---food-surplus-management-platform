package com.lastcrumb.android.ui.home;

import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;
import com.lastcrumb.android.R;
import com.lastcrumb.android.data.model.PickupVerification;
import com.lastcrumb.android.data.network.ApiClient;
import com.lastcrumb.android.data.repository.ReservationRepository;
import com.lastcrumb.android.data.session.SessionManager;
import com.lastcrumb.android.data.storage.KeystoreTokenStorage;
import com.lastcrumb.android.data.storage.TokenStorage;
import com.lastcrumb.android.databinding.ActivityRestaurantHomeBinding;
import com.lastcrumb.android.ui.common.CartBarController;
import com.lastcrumb.android.ui.common.FoodPhotoResolver;
import com.lastcrumb.android.ui.navigation.RoleNavigator;

public class RestaurantHomeActivity extends AppCompatActivity {

    private RestaurantHomeViewModel viewModel;

    private final ActivityResultLauncher<ScanOptions> qrScanner =
            registerForActivityResult(new ScanContract(), result -> {
                if (result.getContents() != null && viewModel != null) {
                    viewModel.verifyCode(result.getContents());
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityRestaurantHomeBinding binding = ActivityRestaurantHomeBinding.inflate(getLayoutInflater());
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

        ReservationRepository repository =
                new ReservationRepository(ApiClient.createReservationApi(tokenStorage));
        viewModel = new ViewModelProvider(this, new RestaurantHomeViewModelFactory(repository))
                .get(RestaurantHomeViewModel.class);

        binding.btnSignOut.setOnClickListener(v -> {
            tokenStorage.clear();
            RoleNavigator.navigateToLogin(this);
        });

        binding.btnScanQr.setOnClickListener(v -> {
            ScanOptions options = new ScanOptions();
            options.setDesiredBarcodeFormats(ScanOptions.QR_CODE);
            options.setPrompt(getString(R.string.restaurant_scan_prompt));
            options.setBeepEnabled(false);
            options.setOrientationLocked(false);
            qrScanner.launch(options);
        });

        binding.btnEnterCode.setOnClickListener(v -> showEnterCodeDialog());
        binding.btnConfirmCash.setOnClickListener(v -> viewModel.confirmCollectedCash());

        viewModel.getUiState().observe(this, state -> {
            boolean busy = state.loading || state.confirming;
            binding.progressBar.setVisibility(busy ? View.VISIBLE : View.GONE);
            binding.btnScanQr.setEnabled(!busy);
            binding.btnEnterCode.setEnabled(!busy);

            if (state.errorMessage != null) {
                binding.tvError.setText(state.errorMessage);
                binding.tvError.setVisibility(View.VISIBLE);
            } else {
                binding.tvError.setVisibility(View.GONE);
            }

            if (state.confirmedMessage != null) {
                binding.tvSuccess.setText(state.confirmedMessage);
                binding.tvSuccess.setVisibility(View.VISIBLE);
            } else {
                binding.tvSuccess.setVisibility(View.GONE);
            }

            if (state.verification != null) {
                renderVerification(binding, state.verification, state.confirming);
                binding.cardVerification.setVisibility(View.VISIBLE);
            } else {
                binding.cardVerification.setVisibility(View.GONE);
            }
        });
    }

    private void renderVerification(
            ActivityRestaurantHomeBinding binding,
            PickupVerification verification,
            boolean confirming) {
        binding.tvItemTitle.setText(CartBarController.formatItemLines(
                verification.items, verification.listingTitle, verification.qty));
        binding.tvQty.setText(String.valueOf(verification.qty));
        binding.tvTotal.setText(FoodPhotoResolver.formatInr(verification.totalAmount));
        binding.tvDeadline.setText(FoodPhotoResolver.formatTime(verification.pickupDeadline));
        binding.btnConfirmCash.setEnabled(!confirming);
    }

    private void showEnterCodeDialog() {
        EditText input = new EditText(this);
        input.setHint(R.string.restaurant_enter_code_hint);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad / 2, pad, pad / 2);

        new AlertDialog.Builder(this)
                .setTitle(R.string.restaurant_enter_code_title)
                .setView(input)
                .setPositiveButton(R.string.restaurant_verify_button, (dialog, which) ->
                        viewModel.verifyCode(input.getText() == null ? "" : input.getText().toString()))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}

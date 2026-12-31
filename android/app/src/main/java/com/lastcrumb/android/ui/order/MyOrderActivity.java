package com.lastcrumb.android.ui.order;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import com.lastcrumb.android.R;
import com.lastcrumb.android.data.model.Reservation;
import com.lastcrumb.android.data.model.ReservationStatus;
import com.lastcrumb.android.data.network.ApiClient;
import com.lastcrumb.android.data.repository.ReservationRepository;
import com.lastcrumb.android.data.session.SessionManager;
import com.lastcrumb.android.data.storage.KeystoreTokenStorage;
import com.lastcrumb.android.data.storage.TokenStorage;
import com.lastcrumb.android.databinding.ActivityMyOrderBinding;
import com.lastcrumb.android.ui.common.CartBarController;
import com.lastcrumb.android.ui.common.FoodPhotoResolver;
import com.lastcrumb.android.ui.navigation.RoleNavigator;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

public class MyOrderActivity extends AppCompatActivity {

    private static final int QR_SIZE_PX = 512;

    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private Runnable timerRunnable;
    private ActivityMyOrderBinding binding;
    private MyOrderViewModel viewModel;
    private Instant activeHoldExpiry;
    private boolean refreshTriggeredForExpiry = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMyOrderBinding.inflate(getLayoutInflater());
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
        viewModel = new ViewModelProvider(
                this, new MyOrderViewModelFactory(repository)).get(MyOrderViewModel.class);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnRefresh.setOnClickListener(v -> viewModel.loadLatestOrder());
        binding.btnRetry.setOnClickListener(v -> viewModel.loadLatestOrder());
        binding.btnPlaceOrder.setOnClickListener(v -> viewModel.placeCurrentOrder());
        binding.btnCancelOrder.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(R.string.order_cancel_dialog_title)
                .setMessage(R.string.order_cancel_dialog_body)
                .setPositiveButton(R.string.order_cancel_confirm, (d, w) -> viewModel.cancelCurrentOrder())
                .setNegativeButton(R.string.order_keep, null)
                .show());

        viewModel.getUiState().observe(this, state -> {
            binding.progressBar.setVisibility(state.loading || state.busyAction ? View.VISIBLE : View.GONE);
            binding.layoutEmpty.setVisibility(state.isEmpty() ? View.VISIBLE : View.GONE);
            binding.layoutError.setVisibility(state.loadError != null ? View.VISIBLE : View.GONE);
            binding.scrollContent.setVisibility(state.reservation != null ? View.VISIBLE : View.GONE);

            if (state.loadError != null) {
                binding.tvLoadError.setText(state.loadError);
            }
            if (state.reservation != null) {
                renderOrder(state.reservation, state.busyAction, state.actionError);
            } else {
                stopCountdown();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (viewModel != null) {
            refreshTriggeredForExpiry = false;
            viewModel.loadLatestOrder();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopCountdown();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopCountdown();
    }

    private void renderOrder(Reservation order, boolean busyAction, String actionError) {
        ReservationStatus status = order.status == null ? ReservationStatus.RESERVED : order.status;

        int titleRes = switch (status) {
            case HELD -> R.string.order_held_title;
            case RESERVED -> R.string.order_ready_title;
            case COMPLETED -> R.string.order_completed_title;
            case CANCELLED -> R.string.order_cancelled_title;
            case EXPIRED -> R.string.order_expired_title;
        };
        binding.tvOrderTitle.setText(titleRes);

        int green = ContextCompat.getColor(this, R.color.lc_green);
        int grey = ContextCompat.getColor(this, R.color.lc_outline);
        binding.barReserved.setBackgroundColor(
                status == ReservationStatus.CANCELLED || status == ReservationStatus.EXPIRED ? grey : green);
        binding.barCollect.setBackgroundColor(
                status == ReservationStatus.RESERVED || status == ReservationStatus.COMPLETED ? green : grey);
        binding.barDone.setBackgroundColor(status == ReservationStatus.COMPLETED ? green : grey);

        if (status == ReservationStatus.HELD) {
            binding.cardHold.setVisibility(View.VISIBLE);
            binding.cardQr.setVisibility(View.GONE);
            binding.btnPlaceOrder.setEnabled(!busyAction);
            startCountdown(order.holdExpiresAt, busyAction);
        } else {
            stopCountdown();
            binding.cardHold.setVisibility(View.GONE);
            binding.cardQr.setVisibility(View.VISIBLE);
            Bitmap qr = QrCodeBitmapGenerator.generate(order.qrToken, QR_SIZE_PX);
            if (qr != null) {
                binding.ivQrCode.setImageBitmap(qr);
            } else {
                binding.ivQrCode.setImageDrawable(null);
            }
            binding.ivQrCode.setAlpha(status == ReservationStatus.RESERVED ? 1f : 0.25f);
            binding.tvQrCaption.setText(status == ReservationStatus.RESERVED
                    ? getString(R.string.order_show_counter)
                    : status.name());
        }

        binding.ivFood.setImageResource(FoodPhotoResolver.imageFor(order.listingTitle,
                order.listingId == null ? order.id : order.listingId));
        binding.tvItemSummary.setText(CartBarController.formatItemLines(
                order.items, order.listingTitle, order.qty));
        String before = FoodPhotoResolver.formatTime(order.pickupDeadline);
        binding.tvOutletMeta.setText(before.isEmpty()
                ? order.restaurantName
                : order.restaurantName + " · before " + before);
        BigDecimal total = CartBarController.computeTotal(order);
        binding.tvCashTotal.setText(FoodPhotoResolver.formatInr(total) + " cash");

        boolean canCancel = status == ReservationStatus.HELD || status == ReservationStatus.RESERVED;
        binding.btnCancelOrder.setVisibility(canCancel ? View.VISIBLE : View.GONE);
        binding.btnCancelOrder.setText(status == ReservationStatus.HELD
                ? R.string.order_cancel_hold_button
                : R.string.order_cancel_button);
        binding.btnCancelOrder.setEnabled(!busyAction);

        if (actionError != null) {
            binding.tvError.setText(actionError);
            binding.tvError.setVisibility(View.VISIBLE);
        } else {
            binding.tvError.setVisibility(View.GONE);
        }
    }

    private void startCountdown(String holdExpiresAtIso, boolean busyAction) {
        stopCountdown();
        activeHoldExpiry = parseInstant(holdExpiresAtIso);
        if (activeHoldExpiry == null) {
            binding.tvHoldTimer.setText("--:--");
            return;
        }
        timerRunnable = new Runnable() {
            @Override
            public void run() {
                if (activeHoldExpiry == null || binding == null) {
                    return;
                }
                long secondsLeft = Duration.between(Instant.now(), activeHoldExpiry).getSeconds();
                if (secondsLeft <= 0) {
                    binding.tvHoldTimer.setText(R.string.order_hold_expired_label);
                    binding.btnPlaceOrder.setEnabled(false);
                    if (!refreshTriggeredForExpiry && viewModel != null) {
                        refreshTriggeredForExpiry = true;
                        viewModel.loadLatestOrder();
                    }
                    return;
                }
                long mins = secondsLeft / 60;
                long secs = secondsLeft % 60;
                binding.tvHoldTimer.setText(String.format(Locale.getDefault(), "%d:%02d", mins, secs));
                binding.btnPlaceOrder.setEnabled(!busyAction);
                timerHandler.postDelayed(this, 1000L);
            }
        };
        timerRunnable.run();
    }

    private void stopCountdown() {
        activeHoldExpiry = null;
        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
            timerRunnable = null;
        }
    }

    private Instant parseInstant(String iso) {
        if (iso == null || iso.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(iso);
        } catch (Exception ex) {
            return null;
        }
    }
}

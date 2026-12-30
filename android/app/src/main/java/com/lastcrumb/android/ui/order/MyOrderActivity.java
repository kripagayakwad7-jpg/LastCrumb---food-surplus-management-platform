package com.lastcrumb.android.ui.order;

import android.graphics.Bitmap;
import android.os.Bundle;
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
import com.lastcrumb.android.ui.common.FoodPhotoResolver;
import com.lastcrumb.android.ui.navigation.RoleNavigator;
import java.math.BigDecimal;

public class MyOrderActivity extends AppCompatActivity {

    private static final int QR_SIZE_PX = 512;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityMyOrderBinding binding = ActivityMyOrderBinding.inflate(getLayoutInflater());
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
        MyOrderViewModel viewModel = new ViewModelProvider(
                this, new MyOrderViewModelFactory(repository)).get(MyOrderViewModel.class);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnRefresh.setOnClickListener(v -> viewModel.loadLatestOrder());
        binding.btnRetry.setOnClickListener(v -> viewModel.loadLatestOrder());
        binding.btnCancelOrder.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(R.string.order_cancel_dialog_title)
                .setMessage(R.string.order_cancel_dialog_body)
                .setPositiveButton(R.string.order_cancel_confirm, (d, w) -> viewModel.cancelCurrentOrder())
                .setNegativeButton(R.string.order_keep, null)
                .show());

        viewModel.getUiState().observe(this, state -> {
            binding.progressBar.setVisibility(state.loading || state.cancelling ? View.VISIBLE : View.GONE);
            binding.layoutEmpty.setVisibility(state.isEmpty() ? View.VISIBLE : View.GONE);
            binding.layoutError.setVisibility(state.loadError != null ? View.VISIBLE : View.GONE);
            binding.scrollContent.setVisibility(state.reservation != null ? View.VISIBLE : View.GONE);

            if (state.loadError != null) {
                binding.tvLoadError.setText(state.loadError);
            }
            if (state.reservation != null) {
                renderOrder(binding, state.reservation, state.cancelling, state.actionError);
            }
        });

        viewModel.loadLatestOrder();
    }

    private void renderOrder(
            ActivityMyOrderBinding binding,
            Reservation order,
            boolean cancelling,
            String actionError) {
        ReservationStatus status = order.status == null ? ReservationStatus.RESERVED : order.status;

        int titleRes = switch (status) {
            case RESERVED -> R.string.order_ready_title;
            case COMPLETED -> R.string.order_completed_title;
            case CANCELLED -> R.string.order_cancelled_title;
            case EXPIRED -> R.string.order_expired_title;
        };
        binding.tvOrderTitle.setText(titleRes);

        int green = ContextCompat.getColor(this, R.color.lc_green);
        int grey = ContextCompat.getColor(this, R.color.lc_outline);
        binding.barReserved.setBackgroundColor(status == ReservationStatus.CANCELLED || status == ReservationStatus.EXPIRED ? grey : green);
        binding.barCollect.setBackgroundColor(status == ReservationStatus.RESERVED || status == ReservationStatus.COMPLETED ? green : grey);
        binding.barDone.setBackgroundColor(status == ReservationStatus.COMPLETED ? green : grey);

        Bitmap qr = QrCodeBitmapGenerator.generate(order.qrToken, QR_SIZE_PX);
        if (qr != null) {
            binding.ivQrCode.setImageBitmap(qr);
        }
        binding.ivQrCode.setAlpha(status == ReservationStatus.RESERVED ? 1f : 0.25f);
        binding.tvQrCaption.setText(status == ReservationStatus.RESERVED
                ? getString(R.string.order_show_counter)
                : status.name());

        binding.ivFood.setImageResource(FoodPhotoResolver.imageFor(order.listingTitle, order.listingId));
        binding.tvItemSummary.setText(order.listingTitle + " × " + order.qty);
        String before = FoodPhotoResolver.formatTime(order.pickupDeadline);
        binding.tvOutletMeta.setText(before.isEmpty()
                ? order.restaurantName
                : order.restaurantName + " · before " + before);
        BigDecimal total = order.unitPrice == null
                ? BigDecimal.ZERO
                : order.unitPrice.multiply(BigDecimal.valueOf(order.qty));
        binding.tvCashTotal.setText(FoodPhotoResolver.formatInr(total) + " cash");

        boolean canCancel = status == ReservationStatus.RESERVED;
        binding.btnCancelOrder.setVisibility(canCancel ? View.VISIBLE : View.GONE);
        binding.btnCancelOrder.setEnabled(!cancelling);

        if (actionError != null) {
            binding.tvError.setText(actionError);
            binding.tvError.setVisibility(View.VISIBLE);
        } else {
            binding.tvError.setVisibility(View.GONE);
        }
    }
}

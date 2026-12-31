package com.lastcrumb.android.ui.common;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;
import com.lastcrumb.android.R;
import com.lastcrumb.android.data.model.Reservation;
import com.lastcrumb.android.data.model.ReservationItem;
import com.lastcrumb.android.data.model.ReservationStatus;
import com.lastcrumb.android.data.repository.ReservationRepository;
import com.lastcrumb.android.ui.order.MyOrderActivity;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Reusable bottom cart bar showing active HELD cart count, cash total, and server-driven countdown.
 */
public final class CartBarController {

    private final Context context;
    private final ReservationRepository repository;
    private final View root;
    private final TextView tvSummary;
    private final TextView tvTimer;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable tickRunnable;
    private Instant holdExpiry;

    public CartBarController(
            Context context,
            ReservationRepository repository,
            View root) {
        this.context = context;
        this.repository = repository;
        this.root = root;
        this.tvSummary = root.findViewById(R.id.tvCartSummary);
        this.tvTimer = root.findViewById(R.id.tvCartTimer);
        this.root.setOnClickListener(v -> context.startActivity(new Intent(context, MyOrderActivity.class)));
    }

    public void refresh() {
        repository.loadActiveCart(new ReservationRepository.OptionalCartCallback() {
            @Override
            public void onLoaded(Reservation activeCart) {
                if (activeCart == null || activeCart.status != ReservationStatus.HELD) {
                    hide();
                    return;
                }
                show(activeCart);
            }

            @Override
            public void onError(String message) {
                // Keep browsing uninterrupted if the optional cart bar call fails transiently.
                hide();
            }
        });
    }

    public void stop() {
        holdExpiry = null;
        if (tickRunnable != null) {
            handler.removeCallbacks(tickRunnable);
            tickRunnable = null;
        }
    }

    private void hide() {
        stop();
        root.setVisibility(View.GONE);
    }

    private void show(Reservation cart) {
        stop();
        BigDecimal total = computeTotal(cart);
        String label = cart.qty == 1 ? "1 item" : cart.qty + " items";
        tvSummary.setText(label + " · " + FoodPhotoResolver.formatInr(total));
        root.setVisibility(View.VISIBLE);

        holdExpiry = parseInstant(cart.holdExpiresAt);
        if (holdExpiry == null) {
            tvTimer.setText(R.string.order_held_title);
            return;
        }
        tickRunnable = new Runnable() {
            @Override
            public void run() {
                if (holdExpiry == null) {
                    return;
                }
                long secsLeft = Duration.between(Instant.now(), holdExpiry).getSeconds();
                if (secsLeft <= 0) {
                    hide();
                    return;
                }
                long mins = secsLeft / 60;
                long secs = secsLeft % 60;
                tvTimer.setText(String.format(Locale.getDefault(), "%d:%02d left to place order", mins, secs));
                handler.postDelayed(this, 1000L);
            }
        };
        tickRunnable.run();
    }

    public static BigDecimal computeTotal(Reservation order) {
        if (order.totalAmount != null) {
            return order.totalAmount;
        }
        if (order.items != null && !order.items.isEmpty()) {
            BigDecimal sum = BigDecimal.ZERO;
            for (ReservationItem item : order.items) {
                if (item.lineTotal != null) {
                    sum = sum.add(item.lineTotal);
                } else if (item.unitPrice != null) {
                    sum = sum.add(item.unitPrice.multiply(BigDecimal.valueOf(item.qty)));
                }
            }
            return sum;
        }
        if (order.unitPrice != null) {
            return order.unitPrice.multiply(BigDecimal.valueOf(order.qty));
        }
        return BigDecimal.ZERO;
    }

    public static String formatItemLines(List<ReservationItem> items, String fallbackTitle, int fallbackQty) {
        if (items == null || items.isEmpty()) {
            return (fallbackTitle == null ? "" : fallbackTitle) + " × " + fallbackQty;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            ReservationItem item = items.get(i);
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(item.listingTitle == null ? "" : item.listingTitle)
                    .append(" × ")
                    .append(item.qty);
            if (item.lineTotal != null) {
                sb.append(" (").append(FoodPhotoResolver.formatInr(item.lineTotal)).append(')');
            }
        }
        return sb.toString();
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

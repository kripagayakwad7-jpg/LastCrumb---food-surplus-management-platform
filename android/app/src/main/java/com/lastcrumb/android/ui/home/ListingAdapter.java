package com.lastcrumb.android.ui.home;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.lastcrumb.android.data.model.Listing;
import com.lastcrumb.android.databinding.ItemListingBinding;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

public class ListingAdapter extends ListAdapter<Listing, ListingAdapter.ListingViewHolder> {

    public interface OnListingClickListener {
        void onListingSelected(Listing listing);
    }

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault());

    private final OnListingClickListener listener;

    public ListingAdapter(OnListingClickListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    @NonNull
    @Override
    public ListingViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemListingBinding binding = ItemListingBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new ListingViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ListingViewHolder holder, int position) {
        holder.bind(getItem(position), listener);
    }

    static class ListingViewHolder extends RecyclerView.ViewHolder {

        private final ItemListingBinding binding;

        ListingViewHolder(ItemListingBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Listing item, OnListingClickListener listener) {
            binding.tvTitle.setText(item.title == null ? "" : item.title);
            binding.tvMeta.setText(formatMeta(item.restaurantName, item.pickupDeadline));
            binding.tvPrice.setText(formatInr(item.price));
            binding.tvStock.setText(item.availableQty + " left");

            binding.getRoot().setOnClickListener(v -> listener.onListingSelected(item));
            binding.btnReserve.setOnClickListener(v -> listener.onListingSelected(item));
        }

        private String formatMeta(String restaurantName, String pickupDeadlineIso) {
            String shop = restaurantName == null ? "" : restaurantName;
            String till = formatDeadline(pickupDeadlineIso);
            return till.isEmpty() ? shop : shop + " · till " + till;
        }

        private String formatDeadline(String iso) {
            if (iso == null || iso.isBlank()) {
                return "";
            }
            try {
                return Instant.parse(iso).atZone(ZoneId.systemDefault()).format(TIME_FORMAT);
            } catch (Exception ex) {
                return "";
            }
        }

        private String formatInr(BigDecimal price) {
            if (price == null) {
                return "₹0";
            }
            BigDecimal stripped = price.stripTrailingZeros();
            if (stripped.scale() <= 0) {
                return "₹" + stripped.toPlainString();
            }
            return "₹" + price.toPlainString();
        }
    }

    private static final DiffUtil.ItemCallback<Listing> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<>() {
                @Override
                public boolean areItemsTheSame(@NonNull Listing oldItem, @NonNull Listing newItem) {
                    return oldItem.id == newItem.id;
                }

                @Override
                public boolean areContentsTheSame(@NonNull Listing oldItem, @NonNull Listing newItem) {
                    return oldItem.version == newItem.version
                            && oldItem.availableQty == newItem.availableQty
                            && Objects.equals(oldItem.title, newItem.title)
                            && Objects.equals(oldItem.price, newItem.price)
                            && Objects.equals(oldItem.pickupDeadline, newItem.pickupDeadline);
                }
            };
}

package com.lastcrumb.android.ui.home;

import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.lastcrumb.android.R;
import com.lastcrumb.android.data.model.Listing;
import com.lastcrumb.android.databinding.ItemListingBinding;
import com.lastcrumb.android.ui.common.FoodPhotoResolver;
import java.util.Objects;

public class ListingAdapter extends ListAdapter<Listing, ListingAdapter.ListingViewHolder> {

    public interface OnListingClickListener {
        void onListingSelected(Listing listing);
    }

    private static final ColorMatrixColorFilter GREYSCALE_FILTER;

    static {
        ColorMatrix matrix = new ColorMatrix();
        matrix.setSaturation(0f);
        GREYSCALE_FILTER = new ColorMatrixColorFilter(matrix);
    }

    private final OnListingClickListener listener;
    private final boolean restaurantClosed;

    public ListingAdapter(OnListingClickListener listener) {
        this(listener, false);
    }

    public ListingAdapter(OnListingClickListener listener, boolean restaurantClosed) {
        super(DIFF_CALLBACK);
        this.listener = listener;
        this.restaurantClosed = restaurantClosed;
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
        holder.bind(getItem(position), listener, restaurantClosed);
    }

    static class ListingViewHolder extends RecyclerView.ViewHolder {

        private final ItemListingBinding binding;

        ListingViewHolder(ItemListingBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Listing item, OnListingClickListener listener, boolean restaurantClosed) {
            var context = binding.getRoot().getContext();
            boolean soldOut = item.availableQty <= 0;
            boolean disabled = restaurantClosed || soldOut;

            binding.tvTitle.setText(item.title == null ? "" : item.title);
            binding.tvMeta.setText(formatMeta(item.restaurantName, item.pickupDeadline));
            binding.tvPrice.setText(FoodPhotoResolver.formatInr(item.price));
            binding.ivPlaceholder.setImageResource(FoodPhotoResolver.imageFor(item.title, item.id));

            if (disabled) {
                binding.ivPlaceholder.setColorFilter(GREYSCALE_FILTER);
                binding.ivPlaceholder.setAlpha(0.7f);
                binding.tvTitle.setAlpha(0.6f);
                binding.tvPrice.setAlpha(0.6f);
                binding.tvStock.setTextColor(ContextCompat.getColor(context, R.color.lc_text_secondary));
                binding.tvStock.setText(restaurantClosed ? "Outlet closed" : "Sold out today");
                binding.btnReserve.setText(restaurantClosed ? R.string.status_closed : R.string.status_sold_out);
                binding.btnReserve.setTextColor(ContextCompat.getColor(context, R.color.lc_text_secondary));
                binding.btnReserve.setEnabled(false);
                binding.getRoot().setOnClickListener(null);
                binding.getRoot().setClickable(false);
            } else {
                // Always clear greyscale filter because RecyclerView reuses row ViewHolders.
                binding.ivPlaceholder.clearColorFilter();
                binding.ivPlaceholder.setAlpha(1f);
                binding.tvTitle.setAlpha(1f);
                binding.tvPrice.setAlpha(1f);
                binding.tvStock.setTextColor(ContextCompat.getColor(context, R.color.lc_terracotta));
                binding.tvStock.setText(item.availableQty + " left");
                binding.btnReserve.setText(R.string.reserve_label);
                binding.btnReserve.setTextColor(ContextCompat.getColor(context, R.color.lc_terracotta));
                binding.btnReserve.setEnabled(true);
                binding.getRoot().setClickable(true);
                binding.getRoot().setOnClickListener(v -> listener.onListingSelected(item));
                binding.btnReserve.setOnClickListener(v -> listener.onListingSelected(item));
            }
        }

        private String formatMeta(String restaurantName, String pickupDeadlineIso) {
            String shop = restaurantName == null ? "" : restaurantName;
            String till = FoodPhotoResolver.formatTime(pickupDeadlineIso);
            return till.isEmpty() ? shop : shop + " · till " + till;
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

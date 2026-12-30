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
import com.lastcrumb.android.data.model.AvailabilityStatus;
import com.lastcrumb.android.data.model.RestaurantBrowseItem;
import com.lastcrumb.android.databinding.ItemRestaurantBinding;
import java.util.Objects;

public class RestaurantAdapter
        extends ListAdapter<RestaurantBrowseItem, RestaurantAdapter.RestaurantViewHolder> {

    public interface OnRestaurantClickListener {
        void onRestaurantSelected(RestaurantBrowseItem restaurant);
    }

    private static final ColorMatrixColorFilter GREYSCALE_FILTER;

    static {
        ColorMatrix matrix = new ColorMatrix();
        matrix.setSaturation(0f);
        GREYSCALE_FILTER = new ColorMatrixColorFilter(matrix);
    }

    private final OnRestaurantClickListener listener;

    public RestaurantAdapter(OnRestaurantClickListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    @NonNull
    @Override
    public RestaurantViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemRestaurantBinding binding = ItemRestaurantBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new RestaurantViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull RestaurantViewHolder holder, int position) {
        holder.bind(getItem(position), listener);
    }

    static class RestaurantViewHolder extends RecyclerView.ViewHolder {

        private final ItemRestaurantBinding binding;

        RestaurantViewHolder(ItemRestaurantBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(RestaurantBrowseItem item, OnRestaurantClickListener listener) {
            var context = binding.getRoot().getContext();
            int[] photos = {
                    R.drawable.shop_cafe_front,
                    R.drawable.food_thali,
                    R.drawable.food_samosa,
                    R.drawable.food_cake,
                    R.drawable.food_biryani,
                    R.drawable.food_pizza,
                    R.drawable.food_dosa,
                    R.drawable.food_burger,
                    R.drawable.food_bread,
                    R.drawable.food_pastries
            };
            int photoIndex = (int) Math.floorMod(item.id, photos.length);
            binding.ivShop.setImageResource(photos[photoIndex]);

            binding.tvName.setText(item.name == null ? "" : item.name);
            binding.tvAddress.setText(item.address == null ? "" : item.address);

            AvailabilityStatus status = item.availabilityStatus == null
                    ? AvailabilityStatus.CLOSED
                    : item.availabilityStatus;

            if (status == AvailabilityStatus.OPEN) {
                // Always clear greyscale filter because RecyclerView reuses card ViewHolders.
                binding.ivShop.clearColorFilter();
                binding.ivShop.setAlpha(1f);
                binding.tvName.setAlpha(1f);
                binding.tvAddress.setAlpha(1f);

                String label = item.availableCount == 1
                        ? "1 item available"
                        : item.availableCount + " items available";
                binding.tvStatus.setText(label);
                binding.tvStatus.setBackgroundColor(ContextCompat.getColor(context, R.color.lc_blush));
                binding.tvStatus.setTextColor(ContextCompat.getColor(context, R.color.lc_terracotta));
            } else {
                binding.ivShop.setColorFilter(GREYSCALE_FILTER);
                binding.ivShop.setAlpha(0.75f);
                binding.tvName.setAlpha(0.65f);
                binding.tvAddress.setAlpha(0.65f);

                binding.tvStatus.setText(status == AvailabilityStatus.CLOSED
                        ? R.string.status_closed
                        : R.string.status_sold_out);
                binding.tvStatus.setBackgroundColor(
                        ContextCompat.getColor(context, R.color.lc_surface_variant));
                binding.tvStatus.setTextColor(
                        ContextCompat.getColor(context, R.color.lc_text_secondary));
            }

            binding.getRoot().setOnClickListener(v -> listener.onRestaurantSelected(item));
        }
    }

    private static final DiffUtil.ItemCallback<RestaurantBrowseItem> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<>() {
                @Override
                public boolean areItemsTheSame(
                        @NonNull RestaurantBrowseItem oldItem,
                        @NonNull RestaurantBrowseItem newItem) {
                    return oldItem.id == newItem.id;
                }

                @Override
                public boolean areContentsTheSame(
                        @NonNull RestaurantBrowseItem oldItem,
                        @NonNull RestaurantBrowseItem newItem) {
                    return oldItem.availabilityStatus == newItem.availabilityStatus
                            && oldItem.availableCount == newItem.availableCount
                            && Objects.equals(oldItem.name, newItem.name)
                            && Objects.equals(oldItem.address, newItem.address);
                }
            };
}

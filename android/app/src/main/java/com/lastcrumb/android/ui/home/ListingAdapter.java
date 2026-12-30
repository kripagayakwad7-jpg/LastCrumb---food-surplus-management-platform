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

        private static final int[] FALLBACK_FOOD_PHOTOS = {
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

        void bind(Listing item, OnListingClickListener listener, boolean restaurantClosed) {
            var context = binding.getRoot().getContext();
            boolean soldOut = item.availableQty <= 0;
            boolean disabled = restaurantClosed || soldOut;

            binding.tvTitle.setText(item.title == null ? "" : item.title);
            binding.tvMeta.setText(formatMeta(item.restaurantName, item.pickupDeadline));
            binding.tvPrice.setText(formatInr(item.price));
            binding.ivPlaceholder.setImageResource(imageFor(item.title, item.id));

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

        private int imageFor(String title, long id) {
            String t = title == null ? "" : title.toLowerCase(Locale.ROOT);
            if (t.contains("thali") || t.contains("khichdi") || t.contains("chapati") || t.contains("paratha")) {
                return R.drawable.food_thali;
            }
            if (t.contains("biryani") || t.contains("pulao") || t.contains("rice")) {
                return R.drawable.food_biryani;
            }
            if (t.contains("dosa")) {
                return R.drawable.food_dosa;
            }
            if (t.contains("pizza")) {
                return R.drawable.food_pizza;
            }
            if (t.contains("burger") || t.contains("roll") || t.contains("sandwich")) {
                return R.drawable.food_burger;
            }
            if (t.contains("croissant") || t.contains("pastr") || t.contains("puff") || t.contains("muffin")) {
                return R.drawable.food_pastries;
            }
            if (t.contains("bread") || t.contains("bun") || t.contains("bakery")) {
                return R.drawable.food_bread;
            }
            if (t.contains("cake") || t.contains("katli") || t.contains("sweet")) {
                return R.drawable.food_cake;
            }
            if (t.contains("samosa") || t.contains("vada") || t.contains("poha") || t.contains("upma")) {
                return R.drawable.food_samosa;
            }
            return FALLBACK_FOOD_PHOTOS[(int) Math.floorMod(id, FALLBACK_FOOD_PHOTOS.length)];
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

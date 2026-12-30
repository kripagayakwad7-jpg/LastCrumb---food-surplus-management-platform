package com.lastcrumb.android.ui.common;

import com.lastcrumb.android.R;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class FoodPhotoResolver {

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault());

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

    private FoodPhotoResolver() {
    }

    public static int imageFor(String title, long id) {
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

    public static String formatTime(String iso) {
        if (iso == null || iso.isBlank()) {
            return "";
        }
        try {
            return Instant.parse(iso).atZone(ZoneId.systemDefault()).format(TIME_FORMAT);
        } catch (Exception ex) {
            return "";
        }
    }

    public static String formatInr(BigDecimal price) {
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

package com.lastcrumb.android.ui.common;

import static org.junit.Assert.assertEquals;

import com.lastcrumb.android.data.model.Reservation;
import com.lastcrumb.android.data.model.ReservationItem;
import java.math.BigDecimal;
import java.util.List;
import org.junit.Test;

public class CartBarControllerTest {

    @Test
    public void computeTotalPrefersServerTotalAmount() {
        Reservation order = new Reservation();
        order.totalAmount = new BigDecimal("140.00");
        order.qty = 3;
        order.unitPrice = new BigDecimal("99.00");

        assertEquals(new BigDecimal("140.00"), CartBarController.computeTotal(order));
    }

    @Test
    public void formatItemLinesListsAllCartItems() {
        ReservationItem item1 = new ReservationItem();
        item1.listingTitle = "Veg Thali";
        item1.qty = 2;
        item1.lineTotal = new BigDecimal("120.00");

        ReservationItem item2 = new ReservationItem();
        item2.listingTitle = "Samosa Pack";
        item2.qty = 1;
        item2.lineTotal = new BigDecimal("40.00");

        String formatted = CartBarController.formatItemLines(
                List.of(item1, item2), "Fallback", 1);

        assertEquals("Veg Thali × 2 (₹120)\nSamosa Pack × 1 (₹40)", formatted);
    }
}

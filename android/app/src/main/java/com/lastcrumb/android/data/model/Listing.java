package com.lastcrumb.android.data.model;

import java.math.BigDecimal;

public class Listing {

    public long id;
    public long restaurantId;
    public String restaurantName;
    public String title;
    public String description;
    public String allergens;
    public BigDecimal price;
    public int initialQty;
    public int availableQty;
    public String preparedAt;
    public String pickupDeadline;
    public long version;
    public String createdAt;
}

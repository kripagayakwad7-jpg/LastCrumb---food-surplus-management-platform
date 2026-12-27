package com.lastcrumb.listing.repository;

import com.lastcrumb.listing.entity.FoodListing;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FoodListingRepository extends JpaRepository<FoodListing, Long> {

    List<FoodListing> findByAvailableQtyGreaterThanAndPickupDeadlineAfterOrderByPickupDeadlineAsc(
            int minQty, Instant now);

    /**
     * Atomic conditional stock decrement. Returns 1 on success, 0 if out of stock or past deadline.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE FoodListing l
            SET l.availableQty = l.availableQty - :qty
            WHERE l.id = :id
              AND l.availableQty >= :qty
              AND l.pickupDeadline > :now
            """)
    int decrementStockIfAvailable(
            @Param("id") Long id,
            @Param("qty") int qty,
            @Param("now") Instant now);

    /**
     * Returns stock after a conditional reservation transition to CANCELLED or EXPIRED succeeds.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE FoodListing l
            SET l.availableQty = l.availableQty + :qty
            WHERE l.id = :id
            """)
    int restoreStock(
            @Param("id") Long id,
            @Param("qty") int qty);
}

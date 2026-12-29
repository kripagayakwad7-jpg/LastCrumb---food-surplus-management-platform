package com.lastcrumb.listing.repository;

import com.lastcrumb.listing.entity.FoodListing;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FoodListingRepository extends JpaRepository<FoodListing, Long> {

    @Query("""
            SELECT l
            FROM FoodListing l
            JOIN FETCH l.restaurant r
            JOIN FETCH r.owner
            WHERE l.id = :id
            """)
    Optional<FoodListing> findByIdWithRestaurantAndOwner(@Param("id") Long id);

    @Query("""
            SELECT l
            FROM FoodListing l
            JOIN FETCH l.restaurant r
            WHERE r.owner.id = :ownerId
            ORDER BY l.createdAt DESC
            """)
    List<FoodListing> findByOwnerIdWithRestaurant(@Param("ownerId") Long ownerId);

    @Query("""
            SELECT l
            FROM FoodListing l
            JOIN FETCH l.restaurant r
            WHERE r.id = :restaurantId
              AND r.status = com.lastcrumb.restaurant.entity.RestaurantStatus.APPROVED
              AND l.pickupDeadline > :now
            ORDER BY CASE WHEN l.availableQty > 0 THEN 0 ELSE 1 END, l.pickupDeadline ASC
            """)
    List<FoodListing> findMenuForCustomer(
            @Param("restaurantId") Long restaurantId,
            @Param("now") Instant now);

    boolean existsByRestaurantId(Long restaurantId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE FoodListing l
            SET l.preparedAt = :preparedAt,
                l.pickupDeadline = :pickupDeadline,
                l.version = l.version + 1
            WHERE l.restaurant.id = :restaurantId
            """)
    int refreshDeadlinesForRestaurant(
            @Param("restaurantId") Long restaurantId,
            @Param("preparedAt") Instant preparedAt,
            @Param("pickupDeadline") Instant pickupDeadline);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE FoodListing l
            SET l.availableQty = 0,
                l.version = l.version + 1
            WHERE l.id = :id
            """)
    int markSoldOut(@Param("id") Long id);

    @Query(
            value = """
                    SELECT l
                    FROM FoodListing l
                    JOIN FETCH l.restaurant r
                    WHERE l.availableQty > 0
                      AND l.pickupDeadline > :now
                      AND r.status = com.lastcrumb.restaurant.entity.RestaurantStatus.APPROVED
                    """,
            countQuery = """
                    SELECT count(l)
                    FROM FoodListing l
                    JOIN l.restaurant r
                    WHERE l.availableQty > 0
                      AND l.pickupDeadline > :now
                      AND r.status = com.lastcrumb.restaurant.entity.RestaurantStatus.APPROVED
                    """)
    Page<FoodListing> findActiveListingsForCustomers(@Param("now") Instant now, Pageable pageable);

    /**
     * Atomic conditional stock decrement. Also increments version so concurrent listing edits
     * cannot overwrite stock reserved at the same time.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE FoodListing l
            SET l.availableQty = l.availableQty - :qty,
                l.version = l.version + 1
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
     * Also increments version so concurrent listing edits see the conflict cleanly.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE FoodListing l
            SET l.availableQty = l.availableQty + :qty,
                l.version = l.version + 1
            WHERE l.id = :id
            """)
    int restoreStock(
            @Param("id") Long id,
            @Param("qty") int qty);

    /**
     * Atomic version-checked edit. Returns 0 if a reservation or another edit bumped version first.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE FoodListing l
            SET l.title = :title,
                l.description = :description,
                l.allergens = :allergens,
                l.price = :price,
                l.initialQty = :initialQty,
                l.availableQty = :availableQty,
                l.preparedAt = :preparedAt,
                l.pickupDeadline = :pickupDeadline,
                l.version = l.version + 1
            WHERE l.id = :id
              AND l.version = :expectedVersion
            """)
    int updateIfVersionMatches(
            @Param("id") Long id,
            @Param("expectedVersion") long expectedVersion,
            @Param("title") String title,
            @Param("description") String description,
            @Param("allergens") String allergens,
            @Param("price") BigDecimal price,
            @Param("initialQty") int initialQty,
            @Param("availableQty") int availableQty,
            @Param("preparedAt") Instant preparedAt,
            @Param("pickupDeadline") Instant pickupDeadline);
}

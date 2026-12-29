package com.lastcrumb.restaurant.repository;

import com.lastcrumb.restaurant.entity.Restaurant;
import com.lastcrumb.restaurant.entity.RestaurantStatus;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RestaurantRepository extends JpaRepository<Restaurant, Long> {

    interface RestaurantAvailabilityProjection {
        Long getId();

        String getName();

        String getAddress();

        LocalTime getOpeningTime();

        LocalTime getClosingTime();

        Double getLatitude();

        Double getLongitude();

        long getAvailableCount();
    }

    List<Restaurant> findByOwnerIdOrderByCreatedAtAsc(Long ownerId);

    boolean existsByOwnerId(Long ownerId);

    List<Restaurant> findByStatusOrderByCreatedAtAsc(RestaurantStatus status);

    @Query("""
            SELECT r.id AS id,
                   r.name AS name,
                   r.address AS address,
                   r.openingTime AS openingTime,
                   r.closingTime AS closingTime,
                   r.latitude AS latitude,
                   r.longitude AS longitude,
                   COUNT(l.id) AS availableCount
            FROM Restaurant r
            LEFT JOIN FoodListing l
              ON l.restaurant.id = r.id
             AND l.availableQty > 0
             AND l.pickupDeadline > :now
            WHERE r.status = com.lastcrumb.restaurant.entity.RestaurantStatus.APPROVED
            GROUP BY r.id, r.name, r.address, r.openingTime, r.closingTime, r.latitude, r.longitude
            ORDER BY r.name ASC
            """)
    List<RestaurantAvailabilityProjection> findApprovedWithAvailableCount(@Param("now") Instant now);
}

package com.lastcrumb.restaurant.repository;

import com.lastcrumb.restaurant.entity.Restaurant;
import com.lastcrumb.restaurant.entity.RestaurantStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RestaurantRepository extends JpaRepository<Restaurant, Long> {

    List<Restaurant> findByOwnerId(Long ownerId);

    boolean existsByOwnerId(Long ownerId);

    List<Restaurant> findByStatus(RestaurantStatus status);
}

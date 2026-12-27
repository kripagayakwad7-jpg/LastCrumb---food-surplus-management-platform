package com.lastcrumb.restaurant.service;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.entity.UserRole;
import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.common.exception.ConflictException;
import com.lastcrumb.common.exception.ForbiddenOperationException;
import com.lastcrumb.common.exception.ResourceNotFoundException;
import com.lastcrumb.restaurant.dto.CreateRestaurantRequest;
import com.lastcrumb.restaurant.dto.RestaurantResponse;
import com.lastcrumb.restaurant.entity.Restaurant;
import com.lastcrumb.restaurant.entity.RestaurantStatus;
import com.lastcrumb.restaurant.repository.RestaurantRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RestaurantService {

    private final RestaurantRepository restaurantRepository;
    private final UserRepository userRepository;

    public RestaurantService(
            RestaurantRepository restaurantRepository,
            UserRepository userRepository) {
        this.restaurantRepository = restaurantRepository;
        this.userRepository = userRepository;
    }

    /**
     * Submits a new outlet starting as PENDING. Locks the owner's user row so concurrent calls
     * cannot bypass the v1 one-outlet-per-owner rule while keeping restaurants.owner_id 1:N.
     */
    @Transactional
    public RestaurantResponse registerOutlet(Long ownerId, CreateRestaurantRequest request) {
        User owner = userRepository.findByIdForUpdate(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        requireActiveRole(owner, UserRole.RESTAURANT, "Only restaurant accounts can register an outlet");

        if (restaurantRepository.existsByOwnerId(ownerId)) {
            throw new ConflictException(
                    "You already have a registered outlet; resubmit it if it was rejected");
        }

        Restaurant restaurant = new Restaurant(
                owner,
                request.name().trim(),
                request.address().trim());
        Restaurant saved = restaurantRepository.save(restaurant);
        return RestaurantResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<RestaurantResponse> getMyOutlets(Long ownerId) {
        User owner = userRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        requireActiveRole(owner, UserRole.RESTAURANT, "Only restaurant accounts can view their outlet");

        return restaurantRepository.findByOwnerIdOrderByCreatedAtAsc(ownerId).stream()
                .map(RestaurantResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RestaurantResponse> listByStatus(Long adminId, RestaurantStatus status) {
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        requireActiveRole(admin, UserRole.ADMIN, "Only admins can list restaurants by status");

        return restaurantRepository.findByStatusOrderByCreatedAtAsc(status).stream()
                .map(RestaurantResponse::from)
                .toList();
    }

    @Transactional
    public RestaurantResponse resubmitRestaurant(
            Long ownerId, Long restaurantId, CreateRestaurantRequest request) {
        User owner = userRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        requireActiveRole(owner, UserRole.RESTAURANT, "Only restaurant accounts can resubmit an outlet");

        Restaurant restaurant = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant not found"));
        if (!restaurant.getOwner().getId().equals(ownerId)) {
            throw new ForbiddenOperationException("You do not own this restaurant");
        }
        if (restaurant.getStatus() != RestaurantStatus.REJECTED) {
            throw new ConflictException("Only REJECTED restaurants can be resubmitted");
        }

        restaurant.resubmit(request.name().trim(), request.address().trim());
        Restaurant saved = restaurantRepository.saveAndFlush(restaurant);
        return RestaurantResponse.from(saved);
    }

    @Transactional
    public RestaurantResponse approveRestaurant(Long adminId, Long restaurantId) {
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        requireActiveRole(admin, UserRole.ADMIN, "Only admins can approve restaurants");

        Restaurant restaurant = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant not found"));
        if (restaurant.getStatus() != RestaurantStatus.PENDING) {
            throw new ConflictException("Only PENDING restaurants can be approved");
        }

        restaurant.approve(admin, Instant.now());
        Restaurant saved = restaurantRepository.saveAndFlush(restaurant);
        return RestaurantResponse.from(saved);
    }

    @Transactional
    public RestaurantResponse rejectRestaurant(Long adminId, Long restaurantId) {
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        requireActiveRole(admin, UserRole.ADMIN, "Only admins can reject restaurants");

        Restaurant restaurant = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant not found"));
        if (restaurant.getStatus() != RestaurantStatus.PENDING) {
            throw new ConflictException("Only PENDING restaurants can be rejected");
        }

        restaurant.reject();
        Restaurant saved = restaurantRepository.saveAndFlush(restaurant);
        return RestaurantResponse.from(saved);
    }

    private void requireActiveRole(User user, UserRole expectedRole, String message) {
        if (user.getDeletedAt() != null || user.isBlocked()) {
            throw new ForbiddenOperationException("Account is blocked or deleted");
        }
        if (user.getRole() != expectedRole) {
            throw new ForbiddenOperationException(message);
        }
    }
}

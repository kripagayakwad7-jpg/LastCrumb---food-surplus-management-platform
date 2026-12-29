package com.lastcrumb.listing.service;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.entity.UserRole;
import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.common.dto.PageResponse;
import com.lastcrumb.common.exception.ConflictException;
import com.lastcrumb.common.exception.ForbiddenOperationException;
import com.lastcrumb.common.exception.ResourceNotFoundException;
import com.lastcrumb.listing.dto.CreateListingRequest;
import com.lastcrumb.listing.dto.ListingResponse;
import com.lastcrumb.listing.dto.UpdateListingRequest;
import com.lastcrumb.listing.entity.FoodListing;
import com.lastcrumb.listing.repository.FoodListingRepository;
import com.lastcrumb.reservation.entity.ReservationStatus;
import com.lastcrumb.reservation.repository.ReservationRepository;
import com.lastcrumb.restaurant.entity.Restaurant;
import com.lastcrumb.restaurant.entity.RestaurantStatus;
import com.lastcrumb.restaurant.repository.RestaurantRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FoodListingService {

    private static final int MAX_PAGE_SIZE = 100;

    private final FoodListingRepository foodListingRepository;
    private final RestaurantRepository restaurantRepository;
    private final ReservationRepository reservationRepository;
    private final UserRepository userRepository;

    public FoodListingService(
            FoodListingRepository foodListingRepository,
            RestaurantRepository restaurantRepository,
            ReservationRepository reservationRepository,
            UserRepository userRepository) {
        this.foodListingRepository = foodListingRepository;
        this.restaurantRepository = restaurantRepository;
        this.reservationRepository = reservationRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public ListingResponse createListing(Long ownerId, CreateListingRequest request) {
        User owner = requireActiveUserWithRole(
                ownerId, UserRole.RESTAURANT, "Only restaurant accounts can create listings");

        List<Restaurant> outlets = restaurantRepository.findByOwnerIdOrderByCreatedAtAsc(owner.getId());
        if (outlets.isEmpty()) {
            throw new ConflictException("Register a restaurant outlet before creating listings");
        }
        Restaurant restaurant = outlets.getFirst();
        if (restaurant.getStatus() != RestaurantStatus.APPROVED) {
            throw new ConflictException("Restaurant must be APPROVED before creating listings");
        }

        Instant now = Instant.now();
        validateTimes(request.preparedAt(), request.pickupDeadline(), now);

        FoodListing listing = new FoodListing(
                restaurant,
                request.title().trim(),
                trimToNull(request.description()),
                trimToNull(request.allergens()),
                request.price(),
                request.initialQty(),
                request.preparedAt(),
                request.pickupDeadline());

        FoodListing saved = foodListingRepository.saveAndFlush(listing);
        return ListingResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<ListingResponse> getMyListings(Long ownerId) {
        requireActiveUserWithRole(ownerId, UserRole.RESTAURANT, "Only restaurant accounts can view their listings");
        return foodListingRepository.findByOwnerIdWithRestaurant(ownerId).stream()
                .map(ListingResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ListingResponse> getRestaurantMenu(Long customerId, Long restaurantId) {
        requireActiveUserWithRole(customerId, UserRole.CUSTOMER, "Only customer accounts can view a restaurant menu");
        Restaurant restaurant = restaurantRepository.findById(restaurantId)
                .filter(r -> r.getStatus() == RestaurantStatus.APPROVED)
                .orElseThrow(() -> new ResourceNotFoundException("Approved restaurant not found"));

        return foodListingRepository.findMenuForCustomer(restaurant.getId(), Instant.now()).stream()
                .map(ListingResponse::from)
                .toList();
    }

    /**
     * Edits a listing only if its version still matches the caller's last read.
     * Both reservation stock updates and listing edits increment version atomically, so an edit
     * can never overwrite stock reserved at the same moment.
     */
    @Transactional
    public ListingResponse updateListing(Long ownerId, Long listingId, UpdateListingRequest request) {
        requireActiveUserWithRole(ownerId, UserRole.RESTAURANT, "Only restaurant accounts can edit listings");

        FoodListing existing = foodListingRepository.findByIdWithRestaurantAndOwner(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Food listing not found"));

        if (!existing.getRestaurant().getOwner().getId().equals(ownerId)) {
            throw new ForbiddenOperationException("You do not own this listing");
        }

        Instant now = Instant.now();
        validateTimes(request.preparedAt(), request.pickupDeadline(), now);

        boolean deadlineChanged = !request.pickupDeadline().equals(existing.getPickupDeadline());
        if (deadlineChanged
                && reservationRepository.existsByListingIdAndStatus(listingId, ReservationStatus.RESERVED)) {
            throw new ConflictException(
                    "Cannot change pickup deadline while active reservations exist");
        }

        // Preserve reserved/sold count so later cancel or expiry never violates available_qty <= initial_qty.
        int reservedOrSold = existing.getInitialQty() - existing.getAvailableQty();
        int nextInitialQty = Math.max(1, request.availableQty() + reservedOrSold);

        int updated = foodListingRepository.updateIfVersionMatches(
                listingId,
                request.version(),
                request.title().trim(),
                trimToNull(request.description()),
                trimToNull(request.allergens()),
                request.price(),
                nextInitialQty,
                request.availableQty(),
                request.preparedAt(),
                request.pickupDeadline());

        if (updated != 1) {
            throw new ConflictException(
                    "Listing was updated concurrently (stock or details changed); refresh and retry");
        }

        FoodListing reloaded = foodListingRepository.findByIdWithRestaurantAndOwner(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Food listing not found"));
        return ListingResponse.from(reloaded);
    }

    @Transactional(readOnly = true)
    public PageResponse<ListingResponse> browseListings(Long customerId, Pageable pageable) {
        requireActiveUserWithRole(customerId, UserRole.CUSTOMER, "Only customer accounts can browse listings");

        int pageNumber = Math.max(pageable.getPageNumber(), 0);
        int pageSize = Math.min(Math.max(pageable.getPageSize(), 1), MAX_PAGE_SIZE);
        Pageable safePageable = PageRequest.of(
                pageNumber, pageSize, Sort.by(Sort.Direction.ASC, "pickupDeadline"));

        Page<ListingResponse> page = foodListingRepository
                .findActiveListingsForCustomers(Instant.now(), safePageable)
                .map(ListingResponse::from);
        return PageResponse.from(page);
    }

    private User requireActiveUserWithRole(Long userId, UserRole expectedRole, String message) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.getDeletedAt() != null || user.isBlocked()) {
            throw new ForbiddenOperationException("Account is blocked or deleted");
        }
        if (user.getRole() != expectedRole) {
            throw new ForbiddenOperationException(message);
        }
        return user;
    }

    private void validateTimes(Instant preparedAt, Instant pickupDeadline, Instant now) {
        if (!pickupDeadline.isAfter(now)) {
            throw new IllegalArgumentException("pickupDeadline must be in the future");
        }
        if (!pickupDeadline.isAfter(preparedAt)) {
            throw new IllegalArgumentException("pickupDeadline must be after preparedAt");
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}

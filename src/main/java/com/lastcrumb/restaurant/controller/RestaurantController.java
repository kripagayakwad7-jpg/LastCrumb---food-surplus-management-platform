package com.lastcrumb.restaurant.controller;

import com.lastcrumb.common.security.CurrentUser;
import com.lastcrumb.listing.dto.ListingResponse;
import com.lastcrumb.listing.service.FoodListingService;
import com.lastcrumb.restaurant.dto.CreateRestaurantRequest;
import com.lastcrumb.restaurant.dto.RestaurantBrowseResponse;
import com.lastcrumb.restaurant.dto.RestaurantResponse;
import com.lastcrumb.restaurant.entity.RestaurantStatus;
import com.lastcrumb.restaurant.service.RestaurantService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/restaurants")
public class RestaurantController {

    private final RestaurantService restaurantService;
    private final FoodListingService foodListingService;

    public RestaurantController(
            RestaurantService restaurantService,
            FoodListingService foodListingService) {
        this.restaurantService = restaurantService;
        this.foodListingService = foodListingService;
    }

    @PostMapping
    @PreAuthorize("hasRole('RESTAURANT')")
    public ResponseEntity<RestaurantResponse> registerOutlet(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateRestaurantRequest request) {
        RestaurantResponse created = restaurantService.registerOutlet(CurrentUser.userId(jwt), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('RESTAURANT')")
    public ResponseEntity<List<RestaurantResponse>> getMyOutlets(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(restaurantService.getMyOutlets(CurrentUser.userId(jwt)));
    }

    @GetMapping("/browse")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<List<RestaurantBrowseResponse>> browseApprovedRestaurants(
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(restaurantService.browseApprovedRestaurants(CurrentUser.userId(jwt)));
    }

    @GetMapping("/{id}/listings")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<List<ListingResponse>> getRestaurantListings(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {
        return ResponseEntity.ok(foodListingService.getRestaurantMenu(CurrentUser.userId(jwt), id));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<RestaurantResponse>> listByStatus(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "PENDING") RestaurantStatus status) {
        return ResponseEntity.ok(restaurantService.listByStatus(CurrentUser.userId(jwt), status));
    }

    @PutMapping("/{id}/resubmit")
    @PreAuthorize("hasRole('RESTAURANT')")
    public ResponseEntity<RestaurantResponse> resubmitRestaurant(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody CreateRestaurantRequest request) {
        return ResponseEntity.ok(
                restaurantService.resubmitRestaurant(CurrentUser.userId(jwt), id, request));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<RestaurantResponse> approveRestaurant(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {
        return ResponseEntity.ok(restaurantService.approveRestaurant(CurrentUser.userId(jwt), id));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<RestaurantResponse> rejectRestaurant(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {
        return ResponseEntity.ok(restaurantService.rejectRestaurant(CurrentUser.userId(jwt), id));
    }
}

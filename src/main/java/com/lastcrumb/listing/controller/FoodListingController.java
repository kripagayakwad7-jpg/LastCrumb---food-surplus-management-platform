package com.lastcrumb.listing.controller;

import com.lastcrumb.common.dto.PageResponse;
import com.lastcrumb.common.security.CurrentUser;
import com.lastcrumb.listing.dto.CreateListingRequest;
import com.lastcrumb.listing.dto.ListingResponse;
import com.lastcrumb.listing.dto.UpdateListingRequest;
import com.lastcrumb.listing.service.FoodListingService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/listings")
public class FoodListingController {

    private final FoodListingService foodListingService;

    public FoodListingController(FoodListingService foodListingService) {
        this.foodListingService = foodListingService;
    }

    @PostMapping
    @PreAuthorize("hasRole('RESTAURANT')")
    public ResponseEntity<ListingResponse> createListing(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateListingRequest request) {
        ListingResponse created = foodListingService.createListing(CurrentUser.userId(jwt), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('RESTAURANT')")
    public ResponseEntity<List<ListingResponse>> getMyListings(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(foodListingService.getMyListings(CurrentUser.userId(jwt)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('RESTAURANT')")
    public ResponseEntity<ListingResponse> updateListing(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody UpdateListingRequest request) {
        return ResponseEntity.ok(foodListingService.updateListing(CurrentUser.userId(jwt), id, request));
    }

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<PageResponse<ListingResponse>> browseListings(
            @AuthenticationPrincipal Jwt jwt,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(foodListingService.browseListings(CurrentUser.userId(jwt), pageable));
    }
}

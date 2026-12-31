package com.lastcrumb.reservation.controller;

import com.lastcrumb.common.security.CurrentUser;
import com.lastcrumb.reservation.dto.AddCartItemRequest;
import com.lastcrumb.reservation.dto.ReservationResponse;
import com.lastcrumb.reservation.service.ReservationService;
import jakarta.validation.Valid;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cart")
public class CartController {

    private final ReservationService reservationService;

    public CartController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping("/items")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ReservationResponse> addItem(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AddCartItemRequest request) {
        ReservationResponse cart = reservationService.addItemToCart(
                CurrentUser.userId(jwt),
                request.listingId(),
                request.qty(),
                request.idempotencyKey());
        return ResponseEntity.status(HttpStatus.CREATED).body(cart);
    }

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ReservationResponse> getActiveCart(@AuthenticationPrincipal Jwt jwt) {
        Optional<ReservationResponse> cart = reservationService.getActiveCart(CurrentUser.userId(jwt));
        return cart.map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/place")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ReservationResponse> placeCart(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(reservationService.placeActiveCart(CurrentUser.userId(jwt)));
    }
}

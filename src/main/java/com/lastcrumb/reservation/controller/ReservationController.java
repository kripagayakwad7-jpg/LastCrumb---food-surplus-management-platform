package com.lastcrumb.reservation.controller;

import com.lastcrumb.common.security.CurrentUser;
import com.lastcrumb.reservation.dto.ConfirmPickupRequest;
import com.lastcrumb.reservation.dto.CreateReservationRequest;
import com.lastcrumb.reservation.dto.PickupVerificationResponse;
import com.lastcrumb.reservation.dto.ReservationResponse;
import com.lastcrumb.reservation.service.ReservationService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reservations")
public class ReservationController {

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ReservationResponse> createReservation(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateReservationRequest request) {
        // Customer ID comes strictly from the verified JWT, never from the request body.
        ReservationResponse created = reservationService.createReservation(
                CurrentUser.userId(jwt),
                request.listingId(),
                request.qty(),
                request.idempotencyKey());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/{id}/place")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ReservationResponse> placeOrder(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {
        return ResponseEntity.ok(reservationService.placeOrder(CurrentUser.userId(jwt), id));
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<List<ReservationResponse>> getMyReservations(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(reservationService.getMyReservations(CurrentUser.userId(jwt)));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<Void> cancelReservation(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {
        reservationService.cancelReservation(CurrentUser.userId(jwt), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/verify-pickup")
    @PreAuthorize("hasRole('RESTAURANT')")
    public ResponseEntity<PickupVerificationResponse> verifyPickup(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ConfirmPickupRequest request) {
        return ResponseEntity.ok(
                reservationService.verifyPickup(CurrentUser.userId(jwt), request.qrToken()));
    }

    @PostMapping("/confirm-pickup")
    @PreAuthorize("hasRole('RESTAURANT')")
    public ResponseEntity<Void> confirmPickup(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ConfirmPickupRequest request) {
        reservationService.confirmPickup(CurrentUser.userId(jwt), request.qrToken());
        return ResponseEntity.noContent().build();
    }
}

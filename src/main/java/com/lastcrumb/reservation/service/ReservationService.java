package com.lastcrumb.reservation.service;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.common.exception.ConflictException;
import com.lastcrumb.common.exception.ForbiddenOperationException;
import com.lastcrumb.common.exception.ResourceNotFoundException;
import com.lastcrumb.listing.entity.FoodListing;
import com.lastcrumb.listing.repository.FoodListingRepository;
import com.lastcrumb.reservation.entity.PaymentMethod;
import com.lastcrumb.reservation.entity.Reservation;
import com.lastcrumb.reservation.repository.ReservationRepository;
import com.lastcrumb.restaurant.entity.RestaurantStatus;
import java.time.Instant;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles customer reservations, cancellations, and restaurant QR pickup verification.
 * Expiry runs separately in {@link ReservationExpiryService}.
 */
@Service
public class ReservationService {

    private final ReservationRepository reservationRepository;
    private final FoodListingRepository foodListingRepository;
    private final UserRepository userRepository;
    private final QrTokenGenerator qrTokenGenerator;

    public ReservationService(
            ReservationRepository reservationRepository,
            FoodListingRepository foodListingRepository,
            UserRepository userRepository,
            QrTokenGenerator qrTokenGenerator) {
        this.reservationRepository = reservationRepository;
        this.foodListingRepository = foodListingRepository;
        this.userRepository = userRepository;
        this.qrTokenGenerator = qrTokenGenerator;
    }

    /**
     * Critical v1 flow. Always pass {@code customerId} from the verified JWT, never from the body.
     */
    @Transactional
    public Reservation createReservation(Long customerId, Long listingId, int qty, String idempotencyKey) {
        if (qty <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency key is required");
        }

        Optional<Reservation> existing =
                reservationRepository.findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey);
        if (existing.isPresent()) {
            return existing.get();
        }

        Instant now = Instant.now();
        User customer = userRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!customer.isEligibleToReserve(now)) {
            throw new ForbiddenOperationException("Account is blocked or deleted");
        }

        FoodListing listing = foodListingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Food listing not found"));
        if (listing.getRestaurant().getStatus() != RestaurantStatus.APPROVED) {
            throw new ConflictException("Restaurant is not approved");
        }

        // Atomic stock update prevents overselling even under 50+ concurrent requests.
        int updated = foodListingRepository.decrementStockIfAvailable(listingId, qty, now);
        if (updated != 1) {
            throw new ConflictException("Not enough stock or pickup deadline has passed");
        }

        // Re-acquire lightweight proxies because the @Modifying query clears the persistence context.
        Reservation reservation = new Reservation(
                userRepository.getReferenceById(customerId),
                foodListingRepository.getReferenceById(listingId),
                qty,
                qrTokenGenerator.generate(),
                idempotencyKey,
                PaymentMethod.CASH);

        try {
            // saveAndFlush forces the INSERT now so constraint violations roll back stock decrement inside this tx.
            return reservationRepository.saveAndFlush(reservation);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException(
                    "Customer already has an active reservation or reused an idempotency key");
        }
    }

    @Transactional
    public void cancelReservation(Long customerId, Long reservationId) {
        Reservation reservation = reservationRepository.findByIdWithListing(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

        if (!reservation.getCustomer().getId().equals(customerId)) {
            throw new ForbiddenOperationException("Cannot cancel another customer's reservation");
        }

        Instant now = Instant.now();
        if (!reservation.getListing().getPickupDeadline().isAfter(now)) {
            throw new ConflictException("Cannot cancel after pickup deadline");
        }

        Long listingId = reservation.getListing().getId();
        int qty = reservation.getQty();

        // Stock is restored strictly once — only if this update flips RESERVED -> CANCELLED.
        int updated = reservationRepository.markCancelledIfReserved(reservationId, now);
        if (updated != 1) {
            throw new ConflictException("Reservation is already in a final state");
        }

        foodListingRepository.restoreStock(listingId, qty);
    }

    @Transactional
    public void confirmPickup(Long restaurantOwnerId, String qrToken) {
        Reservation reservation = reservationRepository.findByQrTokenWithRestaurant(qrToken)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found for QR token"));

        Long ownerId = reservation.getListing().getRestaurant().getOwner().getId();
        if (!ownerId.equals(restaurantOwnerId)) {
            throw new ForbiddenOperationException("You do not own the restaurant for this reservation");
        }

        int updated = reservationRepository.markCompletedIfReserved(reservation.getId(), Instant.now());
        if (updated != 1) {
            throw new ConflictException("Reservation is already completed, cancelled, or expired");
        }
    }
}

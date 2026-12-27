package com.lastcrumb.reservation.service;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.entity.UserRole;
import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.common.exception.ConflictException;
import com.lastcrumb.common.exception.ForbiddenOperationException;
import com.lastcrumb.common.exception.ResourceNotFoundException;
import com.lastcrumb.listing.entity.FoodListing;
import com.lastcrumb.listing.repository.FoodListingRepository;
import com.lastcrumb.reservation.dto.PickupVerificationResponse;
import com.lastcrumb.reservation.dto.ReservationResponse;
import com.lastcrumb.reservation.entity.PaymentMethod;
import com.lastcrumb.reservation.entity.Reservation;
import com.lastcrumb.reservation.repository.ReservationRepository;
import com.lastcrumb.restaurant.entity.RestaurantStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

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
    private final TransactionTemplate writeTx;
    private final TransactionTemplate readTx;

    public ReservationService(
            ReservationRepository reservationRepository,
            FoodListingRepository foodListingRepository,
            UserRepository userRepository,
            QrTokenGenerator qrTokenGenerator,
            PlatformTransactionManager transactionManager) {
        this.reservationRepository = reservationRepository;
        this.foodListingRepository = foodListingRepository;
        this.userRepository = userRepository;
        this.qrTokenGenerator = qrTokenGenerator;
        this.writeTx = new TransactionTemplate(transactionManager);
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    /**
     * Critical v1 flow. Always pass {@code customerId} from the verified JWT, never from the body.
     *
     * <p>Runs the stock decrement + reservation insert in a single transaction. If a concurrent
     * request with the same idempotency key wins the race, catches the constraint failure outside
     * the rolled-back transaction and returns the winning reservation in a fresh read transaction.
     */
    public ReservationResponse createReservation(
            Long customerId, Long listingId, int qty, String idempotencyKey) {
        if (qty <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency key is required");
        }

        try {
            return writeTx.execute(
                    status -> createReservationInTransaction(customerId, listingId, qty, idempotencyKey));
        } catch (DataIntegrityViolationException ex) {
            return findIdempotencyWinner(customerId, idempotencyKey)
                    .orElseThrow(() -> new ConflictException("Customer already has an active reservation"));
        } catch (StockUnavailableException ex) {
            // If two identical requests raced for the last item, the winner blocked our UPDATE,
            // committed its row, and made available_qty=0. Look it up in a fresh read transaction.
            return findIdempotencyWinner(customerId, idempotencyKey)
                    .orElseThrow(() -> new ConflictException(ex.getMessage()));
        }
    }

    private Optional<ReservationResponse> findIdempotencyWinner(Long customerId, String idempotencyKey) {
        Optional<ReservationResponse> result = readTx.execute(status ->
                reservationRepository
                        .findByCustomerIdAndIdempotencyKeyWithDetails(customerId, idempotencyKey)
                        .map(ReservationResponse::from));
        return result == null ? Optional.empty() : result;
    }

    private static final class StockUnavailableException extends RuntimeException {
        private StockUnavailableException(String message) {
            super(message);
        }
    }

    private ReservationResponse createReservationInTransaction(
            Long customerId, Long listingId, int qty, String idempotencyKey) {
        Optional<Reservation> existing = reservationRepository
                .findByCustomerIdAndIdempotencyKeyWithDetails(customerId, idempotencyKey);
        if (existing.isPresent()) {
            return ReservationResponse.from(existing.get());
        }

        Instant now = Instant.now();
        User customer = userRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (customer.getRole() != UserRole.CUSTOMER) {
            throw new ForbiddenOperationException("Only customer accounts can reserve food");
        }
        if (!customer.isEligibleToReserve(now)) {
            throw new ForbiddenOperationException("Account is blocked or deleted");
        }

        FoodListing listing = foodListingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Food listing not found"));
        if (listing.getRestaurant().getStatus() != RestaurantStatus.APPROVED) {
            throw new ConflictException("Restaurant is not approved");
        }

        // Snapshot scalar/display fields before the @Modifying query clears the persistence context.
        String listingTitle = listing.getTitle();
        Long restaurantId = listing.getRestaurant().getId();
        String restaurantName = listing.getRestaurant().getName();
        var unitPrice = listing.getPrice();
        Instant pickupDeadline = listing.getPickupDeadline();

        // Atomic stock update prevents overselling even under 50+ concurrent requests.
        int updated = foodListingRepository.decrementStockIfAvailable(listingId, qty, now);
        if (updated != 1) {
            throw new StockUnavailableException("Not enough stock or pickup deadline has passed");
        }

        Reservation reservation = new Reservation(
                userRepository.getReferenceById(customerId),
                foodListingRepository.getReferenceById(listingId),
                qty,
                unitPrice,
                qrTokenGenerator.generate(),
                idempotencyKey,
                PaymentMethod.CASH);

        // saveAndFlush forces the INSERT now so constraint violations roll back stock decrement in this tx.
        Reservation saved = reservationRepository.saveAndFlush(reservation);
        return new ReservationResponse(
                saved.getId(),
                customerId,
                listingId,
                listingTitle,
                restaurantId,
                restaurantName,
                saved.getQty(),
                saved.getUnitPrice(),
                saved.getStatus(),
                saved.getQrToken(),
                saved.getPaymentMethod(),
                saved.getPaymentStatus(),
                pickupDeadline,
                saved.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public List<ReservationResponse> getMyReservations(Long customerId) {
        User customer = userRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (customer.getDeletedAt() != null || customer.isBlocked()) {
            throw new ForbiddenOperationException("Account is blocked or deleted");
        }
        if (customer.getRole() != UserRole.CUSTOMER) {
            throw new ForbiddenOperationException("Only customer accounts can view their reservations");
        }
        return reservationRepository.findByCustomerIdWithDetails(customerId).stream()
                .map(ReservationResponse::from)
                .toList();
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

    @Transactional(readOnly = true)
    public PickupVerificationResponse verifyPickup(Long restaurantOwnerId, String qrToken) {
        Instant now = Instant.now();
        Reservation reservation = loadAndValidatePickup(restaurantOwnerId, qrToken, now);
        return PickupVerificationResponse.from(reservation);
    }

    @Transactional
    public void confirmPickup(Long restaurantOwnerId, String qrToken) {
        Instant now = Instant.now();
        Reservation reservation = loadAndValidatePickup(restaurantOwnerId, qrToken, now);

        int updated = reservationRepository.markCompletedIfReserved(reservation.getId(), now);
        if (updated != 1) {
            throw new ConflictException("Reservation is already completed, cancelled, or expired");
        }
    }

    private Reservation loadAndValidatePickup(Long restaurantOwnerId, String qrToken, Instant now) {
        Reservation reservation = reservationRepository.findByQrTokenWithRestaurant(qrToken)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found for QR token"));

        var restaurant = reservation.getListing().getRestaurant();
        Long ownerId = restaurant.getOwner().getId();
        if (!ownerId.equals(restaurantOwnerId)) {
            throw new ForbiddenOperationException("You do not own the restaurant for this reservation");
        }
        if (restaurant.getStatus() != RestaurantStatus.APPROVED) {
            throw new ConflictException("Restaurant is not approved");
        }
        if (!reservation.getListing().getPickupDeadline().isAfter(now)) {
            throw new ConflictException("Pickup deadline has passed");
        }
        if (reservation.getStatus().isFinal()) {
            throw new ConflictException("Reservation is already completed, cancelled, or expired");
        }
        return reservation;
    }
}

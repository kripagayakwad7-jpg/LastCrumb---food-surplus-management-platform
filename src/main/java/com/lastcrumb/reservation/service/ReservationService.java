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
import com.lastcrumb.reservation.dto.ReservationItemResponse;
import com.lastcrumb.reservation.dto.ReservationResponse;
import com.lastcrumb.reservation.entity.CartAddRequest;
import com.lastcrumb.reservation.entity.ExpiredReason;
import com.lastcrumb.reservation.entity.PaymentMethod;
import com.lastcrumb.reservation.entity.Reservation;
import com.lastcrumb.reservation.entity.ReservationItem;
import com.lastcrumb.reservation.entity.ReservationStatus;
import com.lastcrumb.reservation.repository.CartAddRequestRepository;
import com.lastcrumb.reservation.repository.ReservationItemRepository;
import com.lastcrumb.reservation.repository.ReservationRepository;
import com.lastcrumb.restaurant.entity.RestaurantStatus;
import com.lastcrumb.restaurant.repository.RestaurantRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Handles multi-item customer carts with a 5-minute server-controlled checkout hold (HELD),
 * order placement (RESERVED + pickup QR), cancellations, and restaurant QR verification.
 * Scheduled expiry runs separately in {@link ReservationExpiryService}.
 */
@Service
public class ReservationService {

    private final ReservationRepository reservationRepository;
    private final ReservationItemRepository reservationItemRepository;
    private final CartAddRequestRepository cartAddRequestRepository;
    private final FoodListingRepository foodListingRepository;
    private final RestaurantRepository restaurantRepository;
    private final UserRepository userRepository;
    private final QrTokenGenerator qrTokenGenerator;
    private final TransactionTemplate writeTx;
    private final TransactionTemplate readTx;
    private final Duration holdDuration;
    private final Duration minBeforePickupForHold;
    private final int maxCartItems;
    private final int holdCooldownThreshold;
    private final Duration holdCooldownWindow;
    private final Duration holdCooldownDuration;

    public ReservationService(
            ReservationRepository reservationRepository,
            ReservationItemRepository reservationItemRepository,
            CartAddRequestRepository cartAddRequestRepository,
            FoodListingRepository foodListingRepository,
            RestaurantRepository restaurantRepository,
            UserRepository userRepository,
            QrTokenGenerator qrTokenGenerator,
            PlatformTransactionManager transactionManager) {
        this(
                reservationRepository,
                reservationItemRepository,
                cartAddRequestRepository,
                foodListingRepository,
                restaurantRepository,
                userRepository,
                qrTokenGenerator,
                transactionManager,
                5,
                10,
                5,
                2,
                30,
                10);
    }

    @Autowired
    public ReservationService(
            ReservationRepository reservationRepository,
            ReservationItemRepository reservationItemRepository,
            CartAddRequestRepository cartAddRequestRepository,
            FoodListingRepository foodListingRepository,
            RestaurantRepository restaurantRepository,
            UserRepository userRepository,
            QrTokenGenerator qrTokenGenerator,
            PlatformTransactionManager transactionManager,
            @Value("${lastcrumb.reservation.hold-duration-minutes:5}") long holdDurationMinutes,
            @Value("${lastcrumb.reservation.min-minutes-before-pickup-for-hold:10}") long minMinutesBeforePickupForHold,
            @Value("${lastcrumb.reservation.max-cart-items:5}") int maxCartItems,
            @Value("${lastcrumb.reservation.hold-cooldown-threshold:2}") int holdCooldownThreshold,
            @Value("${lastcrumb.reservation.hold-cooldown-window-minutes:30}") long holdCooldownWindowMinutes,
            @Value("${lastcrumb.reservation.hold-cooldown-minutes:10}") long holdCooldownMinutes) {
        this.reservationRepository = reservationRepository;
        this.reservationItemRepository = reservationItemRepository;
        this.cartAddRequestRepository = cartAddRequestRepository;
        this.foodListingRepository = foodListingRepository;
        this.restaurantRepository = restaurantRepository;
        this.userRepository = userRepository;
        this.qrTokenGenerator = qrTokenGenerator;
        this.writeTx = new TransactionTemplate(transactionManager);
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
        this.holdDuration = Duration.ofMinutes(holdDurationMinutes);
        this.minBeforePickupForHold = Duration.ofMinutes(minMinutesBeforePickupForHold);
        this.maxCartItems = maxCartItems;
        this.holdCooldownThreshold = holdCooldownThreshold;
        this.holdCooldownWindow = Duration.ofMinutes(holdCooldownWindowMinutes);
        this.holdCooldownDuration = Duration.ofMinutes(holdCooldownMinutes);
    }

    /**
     * Legacy single-item entry point — delegates to {@link #addItemToCart(Long, Long, int, String)}.
     */
    public ReservationResponse createReservation(
            Long customerId, Long listingId, int qty, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency key is required");
        }
        return addItemToCart(customerId, listingId, qty, idempotencyKey);
    }

    /**
     * Adds an item to the customer's 5-minute HELD cart (or starts a new cart if none exists).
     * Never resets {@code hold_expires_at} when adding more items to an active cart.
     */
    public ReservationResponse addItemToCart(
            Long customerId, Long listingId, int qty, String rawIdempotencyKey) {
        if (qty <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
        String idempotencyKey = (rawIdempotencyKey == null || rawIdempotencyKey.isBlank())
                ? UUID.randomUUID().toString()
                : rawIdempotencyKey.trim();

        // Lazily clear an overdue HELD cart in its own committed transaction before attempting a new add.
        expireOverdueHoldIfPresent(customerId, Instant.now());

        CartOutcome outcome;
        try {
            outcome = writeTx.execute(
                    status -> addItemToCartInTransaction(customerId, listingId, qty, idempotencyKey));
        } catch (DataIntegrityViolationException ex) {
            return findIdempotencyWinner(customerId, idempotencyKey)
                    .orElseThrow(() -> new ConflictException("Customer already has an active cart or reservation"));
        } catch (StockUnavailableException ex) {
            return findIdempotencyWinner(customerId, idempotencyKey)
                    .orElseThrow(() -> new ConflictException(ex.getMessage()));
        }
        if (outcome == null) {
            throw new ConflictException("Could not update cart; please try again");
        }
        if (outcome.errorMessage() != null) {
            // Committed outside the throwing path so any lazy hold expiry + stock return persists.
            throw new ConflictException(outcome.errorMessage());
        }
        return outcome.cart();
    }

    private record CartOutcome(ReservationResponse cart, String errorMessage) {
    }

    /**
     * Returns the customer's currently HELD cart, lazily expiring it first if overdue.
     */
    public Optional<ReservationResponse> getActiveCart(Long customerId) {
        requireActiveCustomer(customerId, "Only customer accounts can view their cart");
        expireOverdueHoldIfPresent(customerId, Instant.now());
        Optional<ReservationResponse> active = readTx.execute(status ->
                reservationRepository.findHeldByCustomerIdWithDetails(customerId)
                        .map(this::toReservationResponse));
        return active == null ? Optional.empty() : active;
    }

    /**
     * Places the customer's active HELD cart via {@code POST /api/v1/cart/place}.
     */
    public ReservationResponse placeActiveCart(Long customerId) {
        requireActiveCustomer(customerId, "Only customer accounts can place an order");
        Long heldId = readTx.execute(status ->
                reservationRepository.findHeldByCustomerIdWithDetails(customerId)
                        .map(Reservation::getId)
                        .orElse(null));
        if (heldId == null) {
            throw new ResourceNotFoundException("No active cart to place");
        }
        return placeOrder(customerId, heldId);
    }

    /**
     * Verifies the hold has not expired (even if the scheduled sweep has not run yet),
     * transitions HELD -> RESERVED, and generates the pickup QR token.
     */
    public ReservationResponse placeOrder(Long customerId, Long reservationId) {
        Instant now = Instant.now();
        PlaceOutcome outcome = writeTx.execute(status -> placeOrderInTransaction(customerId, reservationId, now));
        if (outcome == null) {
            throw new ConflictException("Could not place order; please try again");
        }
        if (outcome.expiredErrorMessage() != null) {
            throw new ConflictException(outcome.expiredErrorMessage());
        }
        return outcome.reservation();
    }

    private record PlaceOutcome(ReservationResponse reservation, String expiredErrorMessage) {
    }

    private void expireOverdueHoldIfPresent(Long customerId, Instant now) {
        writeTx.executeWithoutResult(status -> {
            Optional<Long> maybeHeldId = reservationRepository.findHeldIdByCustomerId(customerId);
            if (maybeHeldId.isEmpty()) {
                return;
            }
            Long heldId = maybeHeldId.get();
            // Lock the row first so expiry never races with addItem, cancel, or placeOrder.
            Optional<Reservation> maybeLocked = reservationRepository.lockById(heldId);
            if (maybeLocked.isEmpty()) {
                return;
            }
            Reservation held = maybeLocked.get();
            if (held.getStatus() != ReservationStatus.HELD) {
                return;
            }
            List<ReservationItem> items = reservationItemRepository.findByReservationIdWithListing(heldId);
            boolean holdExpired = held.getHoldExpiresAt() == null || !held.getHoldExpiresAt().isAfter(now);
            boolean anyItemDeadlinePassed = items.stream()
                    .anyMatch(item -> !item.getListing().getPickupDeadline().isAfter(now));
            if (holdExpired || anyItemDeadlinePassed) {
                expireHoldAndRestoreItems(heldId, items, now);
            }
        });
    }

    private int expireHoldAndRestoreItems(Long reservationId, List<ReservationItem> items, Instant now) {
        int updated = reservationRepository.markExpiredIfHeld(reservationId, now);
        if (updated == 1) {
            for (ReservationItem item : items) {
                foodListingRepository.restoreStock(item.getListing().getId(), item.getQty());
            }
        }
        return updated;
    }

    private PlaceOutcome placeOrderInTransaction(Long customerId, Long reservationId, Instant now) {
        // Lock the row before loading its status or items so concurrent addItem/cancel/expiry serialize strictly.
        Reservation reservation = reservationRepository.lockById(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

        if (!reservation.getCustomer().getId().equals(customerId)) {
            throw new ForbiddenOperationException("Cannot place another customer's order");
        }
        if (reservation.getStatus() == ReservationStatus.RESERVED) {
            Reservation loaded = reservationRepository.findByIdWithDetails(reservationId)
                    .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));
            return new PlaceOutcome(toReservationResponse(loaded), null);
        }
        if (reservation.getStatus() != ReservationStatus.HELD) {
            throw new ConflictException("Reservation is already " + reservation.getStatus().name().toLowerCase());
        }

        List<ReservationItem> items = reservationItemRepository.findByReservationIdWithListing(reservationId);
        if (items.isEmpty()) {
            throw new ConflictException("Your cart is empty");
        }

        boolean holdExpired = reservation.getHoldExpiresAt() == null || !reservation.getHoldExpiresAt().isAfter(now);
        boolean deadlinePassed = items.stream()
                .anyMatch(item -> !item.getListing().getPickupDeadline().isAfter(now));
        if (holdExpired || deadlinePassed) {
            expireHoldAndRestoreItems(reservationId, items, now);
            String message = holdExpired
                    ? "Your 5-minute hold expired. Please reserve again."
                    : "Pickup deadline has passed for an item in your cart.";
            return new PlaceOutcome(null, message);
        }

        String qrToken = qrTokenGenerator.generate();
        int updated = reservationRepository.markReservedIfHeld(reservationId, qrToken, now);
        if (updated != 1) {
            Reservation reloaded = reservationRepository.findByIdWithDetails(reservationId)
                    .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));
            if (reloaded.getStatus() == ReservationStatus.RESERVED) {
                return new PlaceOutcome(toReservationResponse(reloaded), null);
            }
            throw new ConflictException("Your hold expired or was cancelled before placing the order");
        }

        Reservation placed = reservationRepository.findByIdWithDetails(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));
        return new PlaceOutcome(toReservationResponse(placed), null);
    }

    private Optional<ReservationResponse> findIdempotencyWinner(Long customerId, String idempotencyKey) {
        Optional<ReservationResponse> result = readTx.execute(status ->
                cartAddRequestRepository
                        .findReservationIdByCustomerIdAndIdempotencyKey(customerId, idempotencyKey)
                        .flatMap(reservationRepository::findByIdWithDetails)
                        .map(this::toReservationResponse));
        return result == null ? Optional.empty() : result;
    }

    private static final class StockUnavailableException extends RuntimeException {
        private StockUnavailableException(String message) {
            super(message);
        }
    }

    private CartOutcome addItemToCartInTransaction(
            Long customerId, Long listingId, int qty, String idempotencyKey) {
        // Check every prior cart-add key first so retrying a timed-out 2nd+ item never double-adds.
        Optional<Long> existingResId = cartAddRequestRepository
                .findReservationIdByCustomerIdAndIdempotencyKey(customerId, idempotencyKey);
        if (existingResId.isPresent()) {
            Reservation existing = reservationRepository.findByIdWithDetails(existingResId.get())
                    .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));
            return new CartOutcome(toReservationResponse(existing), null);
        }

        Instant now = Instant.now();
        requireActiveCustomer(customerId, "Only customer accounts can reserve food");

        FoodListing listing = foodListingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Food listing not found"));
        if (listing.getRestaurant().getStatus() != RestaurantStatus.APPROVED) {
            throw new ConflictException("Restaurant is not approved");
        }

        Long restaurantId = listing.getRestaurant().getId();
        String restaurantName = listing.getRestaurant().getName();
        BigDecimal unitPrice = listing.getPrice();
        Instant pickupDeadline = listing.getPickupDeadline();

        Instant minAllowedDeadline = now.plus(minBeforePickupForHold);
        if (!pickupDeadline.isAfter(minAllowedDeadline)) {
            throw new ConflictException(
                    "Too close to pickup deadline to start a hold (at least "
                            + minBeforePickupForHold.toMinutes() + " minutes required)");
        }

        // Fetch only the ID first (no entity cached), then lock the row before checking status or items.
        Optional<Long> maybeActiveId = reservationRepository.findActiveIdByCustomerId(customerId);
        Long existingHoldId = null;
        if (maybeActiveId.isPresent()) {
            Long activeId = maybeActiveId.get();
            Reservation locked = reservationRepository.lockById(activeId)
                    .orElseThrow(() -> new ConflictException("Your cart changed; please try again."));

            // Re-check idempotency after locking in case a duplicate add committed while waiting.
            Optional<Long> wonWhileWaiting = cartAddRequestRepository
                    .findReservationIdByCustomerIdAndIdempotencyKey(customerId, idempotencyKey);
            if (wonWhileWaiting.isPresent()) {
                Reservation winner = reservationRepository.findByIdWithDetails(wonWhileWaiting.get())
                        .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));
                return new CartOutcome(toReservationResponse(winner), null);
            }

            if (locked.getStatus() == ReservationStatus.RESERVED) {
                throw new ConflictException("You already have an active order. Pick it up or cancel it first.");
            }
            if (locked.getStatus() != ReservationStatus.HELD) {
                throw new ConflictException("Your cart just expired or changed. Please try adding again.");
            }

            // Re-check hold expiry and item deadlines while holding the pessimistic write lock.
            List<ReservationItem> existingItems = reservationItemRepository.findByReservationIdWithListing(activeId);
            boolean holdExpired = locked.getHoldExpiresAt() == null || !locked.getHoldExpiresAt().isAfter(now);
            boolean anyItemDeadlinePassed = existingItems.stream()
                    .anyMatch(item -> !item.getListing().getPickupDeadline().isAfter(now));
            if (holdExpired || anyItemDeadlinePassed) {
                expireHoldAndRestoreItems(activeId, existingItems, now);
                String message = holdExpired
                        ? "Your 5-minute hold expired. Please try adding again."
                        : "Pickup deadline passed for an item in your cart. Please start a new cart.";
                return new CartOutcome(null, message);
            }

            Long lockedRestaurantId = locked.getRestaurant().getId();
            if (!lockedRestaurantId.equals(restaurantId)) {
                String activeRestaurantName = restaurantRepository.findById(lockedRestaurantId)
                        .map(r -> r.getName())
                        .orElse("another outlet");
                throw new ConflictException(
                        "Finish or release your cart from " + activeRestaurantName
                                + " before adding items from " + restaurantName + ".");
            }

            int currentQty = existingItems.stream().mapToInt(ReservationItem::getQty).sum();
            if (currentQty + qty > maxCartItems) {
                throw new ConflictException("Cart limit is " + maxCartItems + " items total.");
            }
            // Keep existingHoldId — hold_expires_at is NEVER restarted when adding more items.
            existingHoldId = activeId;
        } else {
            enforceHoldCooldown(customerId, now);
            if (qty > maxCartItems) {
                throw new ConflictException("Cart limit is " + maxCartItems + " items total.");
            }
        }

        // Atomic stock decrement prevents overselling even under 50+ concurrent requests.
        int updated = foodListingRepository.decrementStockIfAvailable(listingId, qty, minAllowedDeadline);
        if (updated != 1) {
            throw new StockUnavailableException("Not enough stock or pickup deadline is too soon");
        }

        Long targetReservationId;
        if (existingHoldId != null) {
            targetReservationId = existingHoldId;
            Optional<ReservationItem> maybeLine =
                    reservationItemRepository.findByReservationIdAndListingId(targetReservationId, listingId);
            if (maybeLine.isPresent()) {
                maybeLine.get().addQty(qty);
                reservationItemRepository.flush();
            } else {
                ReservationItem newLine = new ReservationItem(
                        reservationRepository.getReferenceById(targetReservationId),
                        foodListingRepository.getReferenceById(listingId),
                        qty,
                        unitPrice);
                reservationItemRepository.saveAndFlush(newLine);
            }
        } else {
            Reservation hold = Reservation.createHold(
                    userRepository.getReferenceById(customerId),
                    restaurantRepository.getReferenceById(restaurantId),
                    idempotencyKey,
                    PaymentMethod.CASH,
                    now.plus(holdDuration));
            Reservation savedHold = reservationRepository.saveAndFlush(hold);
            targetReservationId = savedHold.getId();

            ReservationItem line = new ReservationItem(
                    savedHold,
                    foodListingRepository.getReferenceById(listingId),
                    qty,
                    unitPrice);
            reservationItemRepository.saveAndFlush(line);
        }

        // Record every add request's key in the same transaction so retries never double-add.
        CartAddRequest keyRecord = new CartAddRequest(
                userRepository.getReferenceById(customerId),
                idempotencyKey,
                reservationRepository.getReferenceById(targetReservationId));
        cartAddRequestRepository.saveAndFlush(keyRecord);

        Reservation reloaded = reservationRepository.findByIdWithDetails(targetReservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));
        return new CartOutcome(toReservationResponse(reloaded), null);
    }

    private void enforceHoldCooldown(Long customerId, Instant now) {
        if (holdCooldownThreshold <= 0 || holdCooldownDuration.isZero() || holdCooldownDuration.isNegative()) {
            return;
        }
        List<Instant> recentExpiredHolds = reservationRepository.findRecentExpiredAts(
                customerId, ExpiredReason.HOLD_TIMEOUT, now.minus(holdCooldownWindow));
        if (recentExpiredHolds.size() >= holdCooldownThreshold) {
            Instant cooldownUntil = recentExpiredHolds.getFirst().plus(holdCooldownDuration);
            if (now.isBefore(cooldownUntil)) {
                long minutesLeft = Math.max(1L, Duration.between(now, cooldownUntil).toMinutes() + 1);
                throw new ConflictException(
                        "Too many expired holds. Please wait about " + minutesLeft
                                + " min before starting a new hold.");
            }
        }
    }

    private User requireActiveCustomer(Long customerId, String roleError) {
        User customer = userRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (customer.getRole() != UserRole.CUSTOMER) {
            throw new ForbiddenOperationException(roleError);
        }
        if (!customer.isEligibleToReserve(Instant.now())) {
            throw new ForbiddenOperationException("Account is blocked or deleted");
        }
        return customer;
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
                .map(this::toReservationResponse)
                .toList();
    }

    @Transactional
    public void cancelReservation(Long customerId, Long reservationId) {
        // Lock the row first so concurrent addItem cannot sneak onto the cart after items are read.
        Reservation reservation = reservationRepository.lockById(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

        if (!reservation.getCustomer().getId().equals(customerId)) {
            throw new ForbiddenOperationException("Cannot cancel another customer's reservation");
        }

        List<ReservationItem> items = reservationItemRepository.findByReservationIdWithListing(reservationId);
        Instant now = Instant.now();
        boolean anyDeadlinePassed = items.stream()
                .anyMatch(item -> !item.getListing().getPickupDeadline().isAfter(now));
        if (reservation.getStatus() == ReservationStatus.RESERVED && anyDeadlinePassed) {
            throw new ConflictException("Cannot cancel after pickup deadline");
        }

        // Stock is restored strictly once — only if this update flips HELD/RESERVED -> CANCELLED.
        int updated = reservationRepository.markCancelledIfActive(reservationId, now);
        if (updated != 1) {
            throw new ConflictException("Reservation is already in a final state");
        }

        for (ReservationItem item : items) {
            foodListingRepository.restoreStock(item.getListing().getId(), item.getQty());
        }
    }

    @Transactional(readOnly = true)
    public PickupVerificationResponse verifyPickup(Long restaurantOwnerId, String qrToken) {
        Instant now = Instant.now();
        Reservation reservation = loadAndValidatePickup(restaurantOwnerId, qrToken, now);
        List<ReservationItemResponse> items = reservationItemRepository
                .findByReservationIdWithListing(reservation.getId()).stream()
                .map(ReservationItemResponse::from)
                .toList();
        return PickupVerificationResponse.from(reservation, items);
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

        var restaurant = reservation.getRestaurant();
        if (!restaurant.getOwner().getId().equals(restaurantOwnerId)) {
            throw new ForbiddenOperationException("You do not own the restaurant for this reservation");
        }
        if (restaurant.getStatus() != RestaurantStatus.APPROVED) {
            throw new ConflictException("Restaurant is not approved");
        }
        List<ReservationItem> items = reservationItemRepository.findByReservationIdWithListing(reservation.getId());
        boolean anyDeadlinePassed = items.stream()
                .anyMatch(item -> !item.getListing().getPickupDeadline().isAfter(now));
        if (anyDeadlinePassed) {
            throw new ConflictException("Pickup deadline has passed");
        }
        if (reservation.getStatus() != ReservationStatus.RESERVED) {
            throw new ConflictException("Reservation is already completed, cancelled, expired, or not yet placed");
        }
        return reservation;
    }

    private ReservationResponse toReservationResponse(Reservation reservation) {
        List<ReservationItemResponse> items = reservationItemRepository
                .findByReservationIdWithListing(reservation.getId()).stream()
                .map(ReservationItemResponse::from)
                .toList();
        return ReservationResponse.from(reservation, items);
    }
}

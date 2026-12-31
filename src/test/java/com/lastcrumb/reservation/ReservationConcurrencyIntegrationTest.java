package com.lastcrumb.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.entity.UserRole;
import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.common.exception.ConflictException;
import com.lastcrumb.listing.dto.UpdateListingRequest;
import com.lastcrumb.listing.entity.FoodListing;
import com.lastcrumb.listing.repository.FoodListingRepository;
import com.lastcrumb.listing.service.FoodListingService;
import com.lastcrumb.reservation.dto.ReservationResponse;
import com.lastcrumb.reservation.repository.CartAddRequestRepository;
import com.lastcrumb.reservation.repository.ReservationItemRepository;
import com.lastcrumb.reservation.repository.ReservationRepository;
import com.lastcrumb.reservation.service.ReservationExpiryService;
import com.lastcrumb.reservation.service.ReservationService;
import com.lastcrumb.restaurant.entity.Restaurant;
import com.lastcrumb.restaurant.repository.RestaurantRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Full PostgreSQL 17 integration tests verifying Flyway migrations, SQL constraints,
 * atomic stock decrement under 50-way concurrency, idempotency races, and single stock return.
 *
 * <p>Skipped automatically on machines without Docker; runs in CI or whenever Docker is available.
 */
@SpringBootTest(properties = "spring.task.scheduling.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
class ReservationConcurrencyIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void jwtTestProperties(DynamicPropertyRegistry registry) {
        registry.add("lastcrumb.security.jwt.secret",
                () -> "test-only-jwt-secret-key-at-least-32-bytes-long");
    }

    @Autowired
    private ReservationService reservationService;
    @Autowired
    private ReservationExpiryService expiryService;
    @Autowired
    private FoodListingService foodListingService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RestaurantRepository restaurantRepository;
    @Autowired
    private FoodListingRepository foodListingRepository;
    @Autowired
    private ReservationRepository reservationRepository;
    @Autowired
    private ReservationItemRepository reservationItemRepository;
    @Autowired
    private CartAddRequestRepository cartAddRequestRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User admin;
    private User owner;
    private Restaurant restaurant;

    @BeforeEach
    void setUp() {
        cartAddRequestRepository.deleteAll();
        reservationItemRepository.deleteAll();
        reservationRepository.deleteAll();
        foodListingRepository.deleteAll();
        restaurantRepository.deleteAll();
        userRepository.deleteAll();

        admin = userRepository.save(new User("admin@lastcrumb.test", "hash", null, UserRole.ADMIN));
        owner = userRepository.save(new User("owner@lastcrumb.test", "hash", null, UserRole.RESTAURANT));
        restaurant = new Restaurant(owner, "Bakery One", "Main Street");
        restaurant.approve(admin, Instant.now());
        restaurant = restaurantRepository.save(restaurant);
    }

    @Test
    void flywayConstraintsRejectUppercaseEmailAndMultipleActiveReservations() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO users (email, password_hash, role) VALUES (?, ?, ?)",
                "UPPER@example.com", "hash", "CUSTOMER"))
                .isInstanceOf(DataIntegrityViolationException.class);

        User customer = userRepository.save(new User("single@lastcrumb.test", "hash", null, UserRole.CUSTOMER));
        FoodListing listing1 = saveListing("Box 1", 2, Instant.now().plus(Duration.ofHours(2)));
        FoodListing listing2 = saveListing("Box 2", 2, Instant.now().plus(Duration.ofHours(2)));

        reservationService.createReservation(customer.getId(), listing1.getId(), 1, "key-1");

        assertThatThrownBy(() ->
                reservationService.createReservation(customer.getId(), listing2.getId(), 1, "key-2"))
                .isInstanceOf(ConflictException.class);

        // Listing 2 stock must have rolled back cleanly when the partial unique index fired.
        FoodListing reloaded2 = foodListingRepository.findById(listing2.getId()).orElseThrow();
        assertThat(reloaded2.getAvailableQty()).isEqualTo(2);
    }

    @Test
    void fiftySimultaneousRequestsForOneBoxProduceExactlyOneReservation() throws Exception {
        int threads = 50;
        FoodListing lastBox = saveListing("Last Box", 1, Instant.now().plus(Duration.ofHours(2)));
        List<Long> customerIds = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            User c = userRepository.save(
                    new User("cust" + i + "@lastcrumb.test", "hash", null, UserRole.CUSTOMER));
            customerIds.add(c.getId());
        }

        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (Long customerId : customerIds) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                        reservationService.createReservation(
                                customerId, lastBox.getId(), 1, UUID.randomUUID().toString());
                        successes.incrementAndGet();
                    } catch (ConflictException ex) {
                        conflicts.incrementAndGet();
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                }));
            }
            ready.await();
            start.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        }

        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(threads - 1);
        assertThat(reservationRepository.count()).isEqualTo(1L);
        assertThat(foodListingRepository.findById(lastBox.getId()).orElseThrow().getAvailableQty())
                .isZero();
    }

    @Test
    void concurrentIdenticalRetryForLastItemReturnsSameReservation() throws Exception {
        FoodListing lastBox = saveListing("Final Croissant", 1, Instant.now().plus(Duration.ofHours(2)));
        User customer = userRepository.save(new User("retry@lastcrumb.test", "hash", null, UserRole.CUSTOMER));
        String sameKey = "idem-last-item-1";

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<ReservationResponse> f1 = pool.submit(() -> {
                ready.countDown();
                start.await();
                return reservationService.createReservation(customer.getId(), lastBox.getId(), 1, sameKey);
            });
            Future<ReservationResponse> f2 = pool.submit(() -> {
                ready.countDown();
                start.await();
                return reservationService.createReservation(customer.getId(), lastBox.getId(), 1, sameKey);
            });
            ready.await();
            start.countDown();

            ReservationResponse r1 = f1.get();
            ReservationResponse r2 = f2.get();
            assertThat(r1.id()).isEqualTo(r2.id());
            assertThat(r1.qrToken()).isEqualTo(r2.qrToken());
        }

        assertThat(reservationRepository.count()).isEqualTo(1L);
        assertThat(foodListingRepository.findById(lastBox.getId()).orElseThrow().getAvailableQty())
                .isZero();
    }

    @Test
    void expiryRestoresStockOnceAndIsIdempotent() {
        FoodListing listing = saveListing("Evening Box", 3, Instant.now().plus(Duration.ofMinutes(30)));
        User customer = userRepository.save(new User("expire@lastcrumb.test", "hash", null, UserRole.CUSTOMER));

        ReservationResponse hold = reservationService.createReservation(
                customer.getId(), listing.getId(), 2, "exp-key");
        reservationService.placeOrder(customer.getId(), hold.id());
        assertThat(foodListingRepository.findById(listing.getId()).orElseThrow().getAvailableQty())
                .isEqualTo(1);

        // Move prepared_at and pickup_deadline into the past so the reservation is overdue.
        jdbcTemplate.update(
                "UPDATE food_listings SET prepared_at = now() - interval '3 hours', "
                        + "pickup_deadline = now() - interval '1 minute' WHERE id = ?",
                listing.getId());

        int firstRun = expiryService.expireOverdueReservations();
        int secondRun = expiryService.expireOverdueReservations();

        assertThat(firstRun).isEqualTo(1);
        assertThat(secondRun).isZero();
        assertThat(foodListingRepository.findById(listing.getId()).orElseThrow().getAvailableQty())
                .isEqualTo(3);
    }

    @Test
    void expiredHoldRestoresStockOnceWithoutNoShowPenalty() {
        FoodListing listing = saveListing("Held Box", 3, Instant.now().plus(Duration.ofHours(2)));
        User customer = userRepository.save(new User("holdexp@lastcrumb.test", "hash", null, UserRole.CUSTOMER));

        ReservationResponse hold = reservationService.createReservation(
                customer.getId(), listing.getId(), 2, "hold-exp-key");
        assertThat(hold.qrToken()).isNull();
        assertThat(foodListingRepository.findById(listing.getId()).orElseThrow().getAvailableQty())
                .isEqualTo(1);

        jdbcTemplate.update(
                "UPDATE reservations SET hold_expires_at = now() - interval '1 minute' WHERE id = ?",
                hold.id());

        assertThat(expiryService.expireOverdueReservations()).isEqualTo(1);
        assertThat(expiryService.expireOverdueReservations()).isZero();
        assertThat(foodListingRepository.findById(listing.getId()).orElseThrow().getAvailableQty())
                .isEqualTo(3);
        assertThat(userRepository.findById(customer.getId()).orElseThrow().getBlockedUntil()).isNull();
    }

    @Test
    void concurrentAddAndCancelReturnAllStockToStartingValue() throws Exception {
        FoodListing item1 = saveListing("Item 1", 3, Instant.now().plus(Duration.ofHours(2)));
        FoodListing item2 = saveListing("Item 2", 3, Instant.now().plus(Duration.ofHours(2)));
        User customer = userRepository.save(new User("addcancel@lastcrumb.test", "hash", null, UserRole.CUSTOMER));

        ReservationResponse cart = reservationService.addItemToCart(
                customer.getId(), item1.getId(), 1, "ac-key-1");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<?> addFuture = pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    reservationService.addItemToCart(customer.getId(), item2.getId(), 1, "ac-key-2");
                } catch (ConflictException ignored) {
                    // Acceptable when cancel wins the lock first.
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            });
            Future<?> cancelFuture = pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    reservationService.cancelReservation(customer.getId(), cart.id());
                } catch (ConflictException ignored) {
                    // Acceptable only if state already changed.
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            });
            ready.await();
            start.countDown();
            addFuture.get();
            cancelFuture.get();
        }

        // If add won the lock before cancel, cancel must have restored BOTH items; otherwise cancel won
        // first and add could not leave orphaned stock on a CANCELLED reservation.
        assertThat(foodListingRepository.findById(item1.getId()).orElseThrow().getAvailableQty())
                .isEqualTo(3);
        int item2QtyAfter = foodListingRepository.findById(item2.getId()).orElseThrow().getAvailableQty();
        if (item2QtyAfter != 3) {
            // If add created a brand-new HELD cart after cancel committed, cancelling it returns item2 too.
            reservationService.getActiveCart(customer.getId())
                    .ifPresent(newCart -> reservationService.cancelReservation(customer.getId(), newCart.id()));
        }
        assertThat(foodListingRepository.findById(item1.getId()).orElseThrow().getAvailableQty())
                .isEqualTo(3);
        assertThat(foodListingRepository.findById(item2.getId()).orElseThrow().getAvailableQty())
                .isEqualTo(3);
    }

    @Test
    void retryingSecondItemWithSameKeyAddsOnceAndCancelRestoresExactStock() throws Exception {
        FoodListing item1 = saveListing("First Item", 4, Instant.now().plus(Duration.ofHours(2)));
        FoodListing item2 = saveListing("Second Item", 4, Instant.now().plus(Duration.ofHours(2)));
        User customer = userRepository.save(new User("retry2@lastcrumb.test", "hash", null, UserRole.CUSTOMER));

        ReservationResponse cart = reservationService.addItemToCart(
                customer.getId(), item1.getId(), 1, "r2-first");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<ReservationResponse> f1 = pool.submit(() -> {
                ready.countDown();
                start.await();
                return reservationService.addItemToCart(customer.getId(), item2.getId(), 1, "r2-second-same");
            });
            Future<ReservationResponse> f2 = pool.submit(() -> {
                ready.countDown();
                start.await();
                return reservationService.addItemToCart(customer.getId(), item2.getId(), 1, "r2-second-same");
            });
            ready.await();
            start.countDown();

            ReservationResponse r1 = f1.get();
            ReservationResponse r2 = f2.get();
            assertThat(r1.id()).isEqualTo(cart.id());
            assertThat(r2.id()).isEqualTo(cart.id());
        }

        // Sequential retry with the same key must also be a no-op.
        ReservationResponse third = reservationService.addItemToCart(
                customer.getId(), item2.getId(), 1, "r2-second-same");
        assertThat(third.qty()).isEqualTo(2);
        assertThat(foodListingRepository.findById(item1.getId()).orElseThrow().getAvailableQty())
                .isEqualTo(3);
        assertThat(foodListingRepository.findById(item2.getId()).orElseThrow().getAvailableQty())
                .isEqualTo(3);

        reservationService.cancelReservation(customer.getId(), cart.id());
        assertThat(foodListingRepository.findById(item1.getId()).orElseThrow().getAvailableQty())
                .isEqualTo(4);
        assertThat(foodListingRepository.findById(item2.getId()).orElseThrow().getAvailableQty())
                .isEqualTo(4);
    }

    @Test
    void cartLimitRejectsSixthItemWithoutChangingStock() {
        FoodListing item1 = saveListing("Bulk Box", 10, Instant.now().plus(Duration.ofHours(2)));
        User customer = userRepository.save(new User("cap@lastcrumb.test", "hash", null, UserRole.CUSTOMER));

        reservationService.addItemToCart(customer.getId(), item1.getId(), 4, "cap-1");
        assertThatThrownBy(() ->
                reservationService.addItemToCart(customer.getId(), item1.getId(), 2, "cap-2"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("5 items");

        assertThat(foodListingRepository.findById(item1.getId()).orElseThrow().getAvailableQty())
                .isEqualTo(6);
    }

    @Test
    void staleListingEditCannotOverwriteReservedStock() {
        FoodListing listing = saveListing("Hot Box", 5, Instant.now().plus(Duration.ofHours(2)));
        long originalVersion = listing.getVersion();
        User customer = userRepository.save(new User("race@lastcrumb.test", "hash", null, UserRole.CUSTOMER));

        reservationService.createReservation(customer.getId(), listing.getId(), 2, "race-key");

        FoodListing afterReserve = foodListingRepository.findById(listing.getId()).orElseThrow();
        assertThat(afterReserve.getAvailableQty()).isEqualTo(3);
        assertThat(afterReserve.getVersion()).isEqualTo(originalVersion + 1);

        assertThatThrownBy(() -> foodListingService.updateListing(
                owner.getId(),
                listing.getId(),
                new UpdateListingRequest(
                        originalVersion,
                        "Hot Box",
                        "Edited",
                        "gluten",
                        new BigDecimal("49.00"),
                        5,
                        listing.getPreparedAt(),
                        listing.getPickupDeadline())))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("concurrently");

        assertThat(foodListingRepository.findById(listing.getId()).orElseThrow().getAvailableQty())
                .isEqualTo(3);
    }

    @Test
    void editingStockAfterReservationPreservesCancelAndAllowsNewReservation() {
        FoodListing listing = saveListing("Cancel Safe Box", 5, Instant.now().plus(Duration.ofHours(2)));
        User customer = userRepository.save(new User("cancelsafe@lastcrumb.test", "hash", null, UserRole.CUSTOMER));

        ReservationResponse reserved = reservationService.createReservation(
                customer.getId(), listing.getId(), 2, "cs-key-1");
        FoodListing afterReserve = foodListingRepository.findById(listing.getId()).orElseThrow();
        assertThat(afterReserve.getInitialQty()).isEqualTo(5);
        assertThat(afterReserve.getAvailableQty()).isEqualTo(3);

        // Owner bumps availableQty back to 5 using the latest version; initialQty must become 5 + 2 = 7.
        foodListingService.updateListing(
                owner.getId(),
                listing.getId(),
                new UpdateListingRequest(
                        afterReserve.getVersion(),
                        "Cancel Safe Box",
                        "Restocked",
                        "gluten",
                        new BigDecimal("99.00"),
                        5,
                        afterReserve.getPreparedAt(),
                        afterReserve.getPickupDeadline()));

        // Reservation unitPrice must remain the original 49.00 despite the listing price edit to 99.00.
        assertThat(reservationService.getMyReservations(customer.getId()).getFirst().unitPrice())
                .isEqualByComparingTo("49.00");

        // Changing pickup deadline while an active reservation exists must be rejected.
        FoodListing afterEdit = foodListingRepository.findById(listing.getId()).orElseThrow();
        assertThat(afterEdit.getInitialQty()).isEqualTo(7);
        assertThat(afterEdit.getAvailableQty()).isEqualTo(5);
        assertThatThrownBy(() -> foodListingService.updateListing(
                owner.getId(),
                listing.getId(),
                new UpdateListingRequest(
                        afterEdit.getVersion(),
                        "Cancel Safe Box",
                        "Shortened",
                        "gluten",
                        new BigDecimal("99.00"),
                        5,
                        afterEdit.getPreparedAt(),
                        afterEdit.getPickupDeadline().minus(Duration.ofMinutes(20)))))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("deadline");

        // Cancel returns 2 => initialQty=7, availableQty=7 (never violates available_qty <= initial_qty).
        reservationService.cancelReservation(customer.getId(), reserved.id());
        FoodListing afterCancel = foodListingRepository.findById(listing.getId()).orElseThrow();
        assertThat(afterCancel.getInitialQty()).isEqualTo(7);
        assertThat(afterCancel.getAvailableQty()).isEqualTo(7);

        // Customer is no longer blocked and can reserve again at the updated 99.00 price.
        ReservationResponse next = reservationService.createReservation(
                customer.getId(), listing.getId(), 1, "cs-key-2");
        assertThat(next.unitPrice()).isEqualByComparingTo("99.00");
    }

    private FoodListing saveListing(String title, int qty, Instant deadline) {
        FoodListing listing = new FoodListing(
                restaurant,
                title,
                "Surplus food",
                "gluten",
                new BigDecimal("49.00"),
                qty,
                deadline.minus(Duration.ofHours(3)),
                deadline);
        return foodListingRepository.save(listing);
    }
}

package com.lastcrumb.reservation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.mockito.InOrder;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.entity.UserRole;
import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.common.exception.ConflictException;
import com.lastcrumb.common.exception.ForbiddenOperationException;
import com.lastcrumb.listing.entity.FoodListing;
import com.lastcrumb.listing.repository.FoodListingRepository;
import com.lastcrumb.reservation.dto.PickupVerificationResponse;
import com.lastcrumb.reservation.dto.ReservationResponse;
import com.lastcrumb.reservation.entity.ExpiredReason;
import com.lastcrumb.reservation.entity.PaymentMethod;
import com.lastcrumb.reservation.entity.Reservation;
import com.lastcrumb.reservation.entity.ReservationItem;
import com.lastcrumb.reservation.entity.ReservationStatus;
import com.lastcrumb.reservation.repository.ReservationItemRepository;
import com.lastcrumb.reservation.repository.ReservationRepository;
import com.lastcrumb.restaurant.entity.Restaurant;
import com.lastcrumb.restaurant.repository.RestaurantRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private ReservationItemRepository reservationItemRepository;
    @Mock
    private FoodListingRepository foodListingRepository;
    @Mock
    private RestaurantRepository restaurantRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private QrTokenGenerator qrTokenGenerator;
    @Mock
    private PlatformTransactionManager transactionManager;

    private ReservationService service;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        service = new ReservationService(
                reservationRepository,
                reservationItemRepository,
                foodListingRepository,
                restaurantRepository,
                userRepository,
                qrTokenGenerator,
                transactionManager);
    }

    @Test
    void addItemRejectsNonCustomerAccount() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        when(reservationRepository.findHeldIdByCustomerId(1L)).thenReturn(Optional.empty());
        when(reservationRepository.findByCustomerIdAndIdempotencyKeyWithDetails(1L, "key-1"))
                .thenReturn(Optional.empty());
        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));

        assertThatThrownBy(() -> service.addItemToCart(1L, 10L, 1, "key-1"))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("customer");

        verify(foodListingRepository, never()).decrementStockIfAvailable(anyLong(), anyInt(), any());
    }

    @Test
    void addFirstItemCreatesHeldCartWithoutQrToken() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing listing = listing(10L, restaurant, "Sourdough Loaf", "50.00",
                Instant.now().plus(Duration.ofHours(2)));
        Reservation saved = Reservation.createHold(
                customer, restaurant, "key-ok", PaymentMethod.CASH, Instant.now().plus(Duration.ofMinutes(5)));
        ReflectionTestUtils.setField(saved, "id", 77L);
        ReservationItem item = new ReservationItem(saved, listing, 1, listing.getPrice());

        when(reservationRepository.findHeldIdByCustomerId(2L)).thenReturn(Optional.empty());
        when(reservationRepository.findByCustomerIdAndIdempotencyKeyWithDetails(2L, "key-ok"))
                .thenReturn(Optional.empty());
        when(userRepository.findById(2L)).thenReturn(Optional.of(customer));
        when(foodListingRepository.findById(10L)).thenReturn(Optional.of(listing));
        when(reservationRepository.findActiveIdByCustomerId(2L)).thenReturn(Optional.empty());
        when(reservationRepository.findRecentExpiredAts(eq(2L), eq(ExpiredReason.HOLD_TIMEOUT), any()))
                .thenReturn(List.of());
        when(foodListingRepository.decrementStockIfAvailable(eq(10L), eq(1), any())).thenReturn(1);
        when(userRepository.getReferenceById(2L)).thenReturn(customer);
        when(restaurantRepository.getReferenceById(5L)).thenReturn(restaurant);
        when(foodListingRepository.getReferenceById(10L)).thenReturn(listing);
        when(reservationRepository.saveAndFlush(any(Reservation.class))).thenReturn(saved);
        when(reservationRepository.findByIdWithDetails(77L)).thenReturn(Optional.of(saved));
        when(reservationItemRepository.findByReservationIdWithListing(77L)).thenReturn(List.of(item));

        ReservationResponse dto = service.addItemToCart(2L, 10L, 1, "key-ok");

        assertThat(dto.id()).isEqualTo(77L);
        assertThat(dto.status()).isEqualTo(ReservationStatus.HELD);
        assertThat(dto.qrToken()).isNull();
        assertThat(dto.holdExpiresAt()).isNotNull();
        assertThat(dto.totalAmount()).isEqualByComparingTo("50.00");
        assertThat(dto.items()).hasSize(1);
        verify(qrTokenGenerator, never()).generate();
    }

    @Test
    void addingSecondItemToSameOutletLocksRowFirstAndKeepsOriginalHoldExpiry() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        Instant deadline = Instant.now().plus(Duration.ofHours(2));
        FoodListing thali = listing(10L, restaurant, "Veg Thali", "60.00", deadline);
        FoodListing samosa = listing(11L, restaurant, "Samosa Pack", "40.00", deadline);

        Instant originalExpiry = Instant.now().plus(Duration.ofMinutes(2));
        Reservation activeHold = Reservation.createHold(
                customer, restaurant, "k-1", PaymentMethod.CASH, originalExpiry);
        ReflectionTestUtils.setField(activeHold, "id", 77L);
        ReservationItem item1 = new ReservationItem(activeHold, thali, 1, thali.getPrice());
        ReservationItem item2 = new ReservationItem(activeHold, samosa, 2, samosa.getPrice());

        when(reservationRepository.findHeldIdByCustomerId(2L)).thenReturn(Optional.of(77L));
        when(reservationRepository.lockById(77L)).thenReturn(Optional.of(activeHold));
        when(reservationItemRepository.findByReservationIdWithListing(77L))
                .thenReturn(List.of(item1))
                .thenReturn(List.of(item1))
                .thenReturn(List.of(item1, item2));
        when(reservationRepository.findByCustomerIdAndIdempotencyKeyWithDetails(2L, "k-2"))
                .thenReturn(Optional.empty());
        when(userRepository.findById(2L)).thenReturn(Optional.of(customer));
        when(foodListingRepository.findById(11L)).thenReturn(Optional.of(samosa));
        when(reservationRepository.findActiveIdByCustomerId(2L)).thenReturn(Optional.of(77L));
        when(foodListingRepository.decrementStockIfAvailable(eq(11L), eq(2), any())).thenReturn(1);
        when(reservationItemRepository.findByReservationIdAndListingId(77L, 11L)).thenReturn(Optional.empty());
        when(reservationRepository.getReferenceById(77L)).thenReturn(activeHold);
        when(foodListingRepository.getReferenceById(11L)).thenReturn(samosa);
        when(reservationRepository.findByIdWithDetails(77L)).thenReturn(Optional.of(activeHold));

        ReservationResponse dto = service.addItemToCart(2L, 11L, 2, "k-2");

        assertThat(dto.holdExpiresAt()).isEqualTo(originalExpiry);
        assertThat(dto.qty()).isEqualTo(3);
        assertThat(dto.totalAmount()).isEqualByComparingTo("140.00");
        assertThat(dto.listingTitle()).isEqualTo("Veg Thali + 1 more");
        assertThat(dto.items()).hasSize(2);

        // Lock must happen before reading items or decrementing stock in addItemToCartInTransaction.
        InOrder order = inOrder(reservationRepository, reservationItemRepository, foodListingRepository);
        order.verify(reservationRepository).findActiveIdByCustomerId(2L);
        order.verify(reservationRepository).lockById(77L);
        order.verify(reservationItemRepository).findByReservationIdWithListing(77L);
        order.verify(foodListingRepository).decrementStockIfAvailable(eq(11L), eq(2), any());
    }

    @Test
    void addItemRejectsWithoutTouchingStockIfCartExpiredWhileWaitingForLock() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        Instant deadline = Instant.now().plus(Duration.ofHours(2));
        FoodListing thali = listing(10L, restaurant, "Veg Thali", "60.00", deadline);
        FoodListing samosa = listing(11L, restaurant, "Samosa Pack", "40.00", deadline);

        Reservation stillHeldDuringPreflight = Reservation.createHold(
                customer, restaurant, "k-1", PaymentMethod.CASH, Instant.now().plus(Duration.ofMinutes(1)));
        ReflectionTestUtils.setField(stillHeldDuringPreflight, "id", 77L);

        Reservation expiredAfterLock = Reservation.createHold(
                customer, restaurant, "k-1", PaymentMethod.CASH, Instant.now().minus(Duration.ofSeconds(1)));
        ReflectionTestUtils.setField(expiredAfterLock, "id", 77L);
        ReflectionTestUtils.setField(expiredAfterLock, "status", ReservationStatus.EXPIRED);

        when(reservationRepository.findHeldIdByCustomerId(2L)).thenReturn(Optional.of(77L));
        when(reservationRepository.lockById(77L))
                .thenReturn(Optional.of(stillHeldDuringPreflight))
                .thenReturn(Optional.of(expiredAfterLock));
        when(reservationItemRepository.findByReservationIdWithListing(77L))
                .thenReturn(List.of(new ReservationItem(stillHeldDuringPreflight, thali, 1, thali.getPrice())));
        when(reservationRepository.findByCustomerIdAndIdempotencyKeyWithDetails(2L, "k-2"))
                .thenReturn(Optional.empty());
        when(userRepository.findById(2L)).thenReturn(Optional.of(customer));
        when(foodListingRepository.findById(11L)).thenReturn(Optional.of(samosa));
        when(reservationRepository.findActiveIdByCustomerId(2L)).thenReturn(Optional.of(77L));

        assertThatThrownBy(() -> service.addItemToCart(2L, 11L, 1, "k-2"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("expired");

        verify(foodListingRepository, never()).decrementStockIfAvailable(anyLong(), anyInt(), any());
        verify(reservationItemRepository, never()).saveAndFlush(any());
    }

    @Test
    void twoCustomersRacingForLastItemAllowOnlyOneHold() {
        User customer2 = user(3L, "c2@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing lastItem = listing(10L, restaurant, "Last Box", "50.00",
                Instant.now().plus(Duration.ofHours(2)));

        when(reservationRepository.findHeldIdByCustomerId(3L)).thenReturn(Optional.empty());
        when(reservationRepository.findByCustomerIdAndIdempotencyKeyWithDetails(3L, "c2-key"))
                .thenReturn(Optional.empty());
        when(userRepository.findById(3L)).thenReturn(Optional.of(customer2));
        when(foodListingRepository.findById(10L)).thenReturn(Optional.of(lastItem));
        when(reservationRepository.findActiveIdByCustomerId(3L)).thenReturn(Optional.empty());
        when(reservationRepository.findRecentExpiredAts(eq(3L), eq(ExpiredReason.HOLD_TIMEOUT), any()))
                .thenReturn(List.of());
        when(foodListingRepository.decrementStockIfAvailable(eq(10L), eq(1), any())).thenReturn(0);

        assertThatThrownBy(() -> service.addItemToCart(3L, 10L, 1, "c2-key"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Not enough stock");
    }

    @Test
    void addItemRejectsDifferentRestaurantWhileCartActive() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner1 = user(1L, "o1@example.com", UserRole.RESTAURANT);
        User owner2 = user(9L, "o2@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant rest1 = approvedRestaurant(5L, owner1, admin, "Cafe One");
        Restaurant rest2 = approvedRestaurant(6L, owner2, admin, "Cafe Two");
        FoodListing otherItem = listing(20L, rest2, "Pizza", "90.00", Instant.now().plus(Duration.ofHours(2)));
        Reservation activeHold = Reservation.createHold(
                customer, rest1, "k-1", PaymentMethod.CASH, Instant.now().plus(Duration.ofMinutes(4)));
        ReflectionTestUtils.setField(activeHold, "id", 77L);
        FoodListing existingListing = listing(10L, rest1, "Thali", "60.00", Instant.now().plus(Duration.ofHours(2)));
        ReservationItem existingItem = new ReservationItem(activeHold, existingListing, 1, existingListing.getPrice());

        when(reservationRepository.findHeldIdByCustomerId(2L)).thenReturn(Optional.of(77L));
        when(reservationRepository.lockById(77L)).thenReturn(Optional.of(activeHold));
        when(reservationItemRepository.findByReservationIdWithListing(77L)).thenReturn(List.of(existingItem));
        when(reservationRepository.findByCustomerIdAndIdempotencyKeyWithDetails(2L, "k-2"))
                .thenReturn(Optional.empty());
        when(userRepository.findById(2L)).thenReturn(Optional.of(customer));
        when(foodListingRepository.findById(20L)).thenReturn(Optional.of(otherItem));
        when(reservationRepository.findActiveIdByCustomerId(2L)).thenReturn(Optional.of(77L));
        when(restaurantRepository.findById(5L)).thenReturn(Optional.of(rest1));

        assertThatThrownBy(() -> service.addItemToCart(2L, 20L, 1, "k-2"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Cafe One");

        verify(foodListingRepository, never()).decrementStockIfAvailable(anyLong(), anyInt(), any());
    }

    @Test
    void addItemRejectsHoldWhenLessThanTenMinutesRemain() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing closingSoon = listing(10L, restaurant, "Warm Roll", "40.00",
                Instant.now().plus(Duration.ofMinutes(8)));

        when(reservationRepository.findHeldIdByCustomerId(2L)).thenReturn(Optional.empty());
        when(reservationRepository.findByCustomerIdAndIdempotencyKeyWithDetails(2L, "key-soon"))
                .thenReturn(Optional.empty());
        when(userRepository.findById(2L)).thenReturn(Optional.of(customer));
        when(foodListingRepository.findById(10L)).thenReturn(Optional.of(closingSoon));

        assertThatThrownBy(() -> service.addItemToCart(2L, 10L, 1, "key-soon"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("10 minutes");

        verify(foodListingRepository, never()).decrementStockIfAvailable(anyLong(), anyInt(), any());
    }

    @Test
    void addItemRejectsDuringHoldCooldownAfterTwoExpiredHolds() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing listing = listing(10L, restaurant, "Box", "40.00", Instant.now().plus(Duration.ofHours(2)));

        when(reservationRepository.findHeldIdByCustomerId(2L)).thenReturn(Optional.empty());
        when(reservationRepository.findByCustomerIdAndIdempotencyKeyWithDetails(2L, "key-cool"))
                .thenReturn(Optional.empty());
        when(userRepository.findById(2L)).thenReturn(Optional.of(customer));
        when(foodListingRepository.findById(10L)).thenReturn(Optional.of(listing));
        when(reservationRepository.findActiveIdByCustomerId(2L)).thenReturn(Optional.empty());
        when(reservationRepository.findRecentExpiredAts(eq(2L), eq(ExpiredReason.HOLD_TIMEOUT), any()))
                .thenReturn(List.of(
                        Instant.now().minus(Duration.ofMinutes(2)),
                        Instant.now().minus(Duration.ofMinutes(12))));

        assertThatThrownBy(() -> service.addItemToCart(2L, 10L, 1, "key-cool"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Too many expired holds");

        verify(foodListingRepository, never()).decrementStockIfAvailable(anyLong(), anyInt(), any());
    }

    @Test
    void addItemReturnsWinningCartOnConcurrentIdempotencyRetry() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing listing = listing(10L, restaurant, "Croissant", "50.00",
                Instant.now().plus(Duration.ofHours(1)));
        Reservation winner = Reservation.createHold(
                customer, restaurant, "same-key", PaymentMethod.CASH, Instant.now().plus(Duration.ofMinutes(5)));
        ReflectionTestUtils.setField(winner, "id", 55L);
        ReservationItem winnerItem = new ReservationItem(winner, listing, 1, listing.getPrice());

        when(reservationRepository.findHeldIdByCustomerId(2L)).thenReturn(Optional.empty());
        when(reservationRepository.findByCustomerIdAndIdempotencyKeyWithDetails(2L, "same-key"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(winner));
        when(userRepository.findById(2L)).thenReturn(Optional.of(customer));
        when(foodListingRepository.findById(10L)).thenReturn(Optional.of(listing));
        when(reservationRepository.findActiveIdByCustomerId(2L)).thenReturn(Optional.empty());
        when(reservationRepository.findRecentExpiredAts(eq(2L), eq(ExpiredReason.HOLD_TIMEOUT), any()))
                .thenReturn(List.of());
        when(foodListingRepository.decrementStockIfAvailable(eq(10L), eq(1), any())).thenReturn(1);
        when(userRepository.getReferenceById(2L)).thenReturn(customer);
        when(restaurantRepository.getReferenceById(5L)).thenReturn(restaurant);
        when(reservationRepository.saveAndFlush(any(Reservation.class)))
                .thenThrow(new DataIntegrityViolationException("uq_reservations_customer_idempotency"));
        when(reservationItemRepository.findByReservationIdWithListing(55L)).thenReturn(List.of(winnerItem));

        ReservationResponse response = service.addItemToCart(2L, 10L, 1, "same-key");

        assertThat(response.id()).isEqualTo(55L);
        assertThat(response.listingTitle()).isEqualTo("Croissant");
    }

    @Test
    void placeOrderAfterFiveMinutesExpiresHoldRestoresAllItemsOnce() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        Instant deadline = Instant.now().plus(Duration.ofHours(2));
        FoodListing thali = listing(10L, restaurant, "Veg Thali", "60.00", deadline);
        FoodListing samosa = listing(11L, restaurant, "Samosa", "40.00", deadline);

        Reservation expiredHold = Reservation.createHold(
                customer, restaurant, "hold-exp", PaymentMethod.CASH,
                Instant.now().minus(Duration.ofSeconds(10)));
        ReflectionTestUtils.setField(expiredHold, "id", 102L);

        when(reservationRepository.lockById(102L)).thenReturn(Optional.of(expiredHold));
        when(reservationItemRepository.findByReservationIdWithListing(102L))
                .thenReturn(List.of(
                        new ReservationItem(expiredHold, thali, 2, thali.getPrice()),
                        new ReservationItem(expiredHold, samosa, 1, samosa.getPrice())));
        when(reservationRepository.markExpiredIfHeld(eq(102L), any())).thenReturn(1);

        assertThatThrownBy(() -> service.placeOrder(2L, 102L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("5-minute hold expired");

        verify(foodListingRepository).restoreStock(10L, 2);
        verify(foodListingRepository).restoreStock(11L, 1);
        verify(reservationRepository, never()).markReservedIfHeld(anyLong(), any(), any());
    }

    @Test
    void placeOrderTransitionsMultiItemHoldToReservedWithQrToken() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        Instant deadline = Instant.now().plus(Duration.ofHours(2));
        FoodListing thali = listing(10L, restaurant, "Veg Thali", "60.00", deadline);
        Reservation hold = Reservation.createHold(
                customer, restaurant, "hold-ok", PaymentMethod.CASH,
                Instant.now().plus(Duration.ofMinutes(4)));
        ReflectionTestUtils.setField(hold, "id", 101L);
        Reservation placed = new Reservation(customer, restaurant, "qr-placed", "hold-ok", PaymentMethod.CASH);
        ReflectionTestUtils.setField(placed, "id", 101L);

        when(reservationRepository.lockById(101L)).thenReturn(Optional.of(hold));
        when(reservationRepository.findByIdWithDetails(101L)).thenReturn(Optional.of(placed));
        when(reservationItemRepository.findByReservationIdWithListing(101L))
                .thenReturn(List.of(new ReservationItem(hold, thali, 2, thali.getPrice())));
        when(qrTokenGenerator.generate()).thenReturn("qr-placed");
        when(reservationRepository.markReservedIfHeld(eq(101L), eq("qr-placed"), any())).thenReturn(1);

        ReservationResponse dto = service.placeOrder(2L, 101L);

        assertThat(dto.status()).isEqualTo(ReservationStatus.RESERVED);
        assertThat(dto.qrToken()).isEqualTo("qr-placed");
        assertThat(dto.totalAmount()).isEqualByComparingTo("120.00");
    }

    @Test
    void verifyPickupReturnsAllItemsAndTotalWithoutCompleting() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        Instant deadline = Instant.now().plus(Duration.ofHours(1));
        FoodListing thali = listing(10L, restaurant, "Veg Thali", "60.00", deadline);
        FoodListing samosa = listing(11L, restaurant, "Samosa", "25.50", deadline);
        Reservation reservation = new Reservation(customer, restaurant, "qr-verify", "key-v", PaymentMethod.CASH);
        ReflectionTestUtils.setField(reservation, "id", 91L);

        when(reservationRepository.findByQrTokenWithRestaurant("qr-verify"))
                .thenReturn(Optional.of(reservation));
        when(reservationItemRepository.findByReservationIdWithListing(91L))
                .thenReturn(List.of(
                        new ReservationItem(reservation, thali, 2, thali.getPrice()),
                        new ReservationItem(reservation, samosa, 2, samosa.getPrice())));

        PickupVerificationResponse response = service.verifyPickup(1L, "qr-verify");

        assertThat(response.reservationId()).isEqualTo(91L);
        assertThat(response.listingTitle()).isEqualTo("Veg Thali + 1 more");
        assertThat(response.qty()).isEqualTo(4);
        assertThat(response.totalAmount()).isEqualByComparingTo("171.00");
        assertThat(response.items()).hasSize(2);
        verify(reservationRepository, never()).markCompletedIfReserved(anyLong(), any());
    }

    @Test
    void confirmPickupRejectsAlreadyCompletedOrWrongOwner() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing thali = listing(10L, restaurant, "Veg Thali", "50.00",
                Instant.now().plus(Duration.ofHours(1)));
        Reservation completed = new Reservation(customer, restaurant, "qr-done", "k-d", PaymentMethod.CASH);
        ReflectionTestUtils.setField(completed, "id", 95L);
        ReflectionTestUtils.setField(completed, "status", ReservationStatus.COMPLETED);

        when(reservationRepository.findByQrTokenWithRestaurant("qr-done"))
                .thenReturn(Optional.of(completed));
        when(reservationItemRepository.findByReservationIdWithListing(95L))
                .thenReturn(List.of(new ReservationItem(completed, thali, 1, thali.getPrice())));

        assertThatThrownBy(() -> service.confirmPickup(1L, "qr-done"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already completed");
        assertThatThrownBy(() -> service.verifyPickup(999L, "qr-done"))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void cancelRestoresStockOnlyWhenConditionalUpdateSucceeds() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing puffs = listing(10L, restaurant, "Puffs", "50.00",
                Instant.now().plus(Duration.ofHours(1)));
        Reservation reservation = new Reservation(customer, restaurant, "qr-c", "key-c", PaymentMethod.CASH);
        ReflectionTestUtils.setField(reservation, "id", 90L);

        when(reservationRepository.findByIdWithDetails(90L)).thenReturn(Optional.of(reservation));
        when(reservationItemRepository.findByReservationIdWithListing(90L))
                .thenReturn(List.of(new ReservationItem(reservation, puffs, 2, puffs.getPrice())));
        when(reservationRepository.markCancelledIfActive(eq(90L), any())).thenReturn(0);

        assertThatThrownBy(() -> service.cancelReservation(2L, 90L))
                .isInstanceOf(ConflictException.class);

        verify(foodListingRepository, never()).restoreStock(anyLong(), anyInt());
    }

    private User user(Long id, String email, UserRole role) {
        User user = new User(email, "hashed", null, role);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private Restaurant approvedRestaurant(Long id, User owner, User admin, String name) {
        Restaurant r = new Restaurant(owner, name, "12 Main Rd");
        ReflectionTestUtils.setField(r, "id", id);
        r.approve(admin, Instant.now().minus(Duration.ofDays(1)));
        return r;
    }

    private FoodListing listing(Long id, Restaurant restaurant, String title, String price, Instant deadline) {
        FoodListing l = new FoodListing(
                restaurant,
                title,
                "Fresh surplus",
                "gluten",
                new BigDecimal(price),
                5,
                deadline.minus(Duration.ofHours(3)),
                deadline);
        ReflectionTestUtils.setField(l, "id", id);
        return l;
    }
}

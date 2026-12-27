package com.lastcrumb.reservation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.entity.UserRole;
import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.common.exception.ConflictException;
import com.lastcrumb.common.exception.ForbiddenOperationException;
import com.lastcrumb.listing.entity.FoodListing;
import com.lastcrumb.listing.repository.FoodListingRepository;
import com.lastcrumb.reservation.dto.PickupVerificationResponse;
import com.lastcrumb.reservation.dto.ReservationResponse;
import com.lastcrumb.reservation.entity.PaymentMethod;
import com.lastcrumb.reservation.entity.Reservation;
import com.lastcrumb.reservation.entity.ReservationStatus;
import com.lastcrumb.reservation.repository.ReservationRepository;
import com.lastcrumb.restaurant.entity.Restaurant;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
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
    private FoodListingRepository foodListingRepository;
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
                foodListingRepository,
                userRepository,
                qrTokenGenerator,
                transactionManager);
    }

    @Test
    void createReservationRejectsNonCustomerAccount() {
        User restaurantOwner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        when(reservationRepository.findByCustomerIdAndIdempotencyKeyWithDetails(1L, "key-1"))
                .thenReturn(Optional.empty());
        when(userRepository.findById(1L)).thenReturn(Optional.of(restaurantOwner));

        assertThatThrownBy(() -> service.createReservation(1L, 10L, 1, "key-1"))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("customer");

        verify(foodListingRepository, never()).decrementStockIfAvailable(anyLong(), anyInt(), any());
    }

    @Test
    void createReservationReturnsSnapshotDtoWithListingDetails() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing listing = listing(10L, restaurant, "Sourdough Loaf", Instant.now().plus(Duration.ofHours(2)));

        when(reservationRepository.findByCustomerIdAndIdempotencyKeyWithDetails(2L, "key-ok"))
                .thenReturn(Optional.empty());
        when(userRepository.findById(2L)).thenReturn(Optional.of(customer));
        when(foodListingRepository.findById(10L)).thenReturn(Optional.of(listing));
        when(foodListingRepository.decrementStockIfAvailable(eq(10L), eq(1), any())).thenReturn(1);
        when(userRepository.getReferenceById(2L)).thenReturn(customer);
        when(foodListingRepository.getReferenceById(10L)).thenReturn(listing);
        when(qrTokenGenerator.generate()).thenReturn("qr-123");
        when(reservationRepository.saveAndFlush(any(Reservation.class))).thenAnswer(inv -> {
            Reservation r = inv.getArgument(0);
            ReflectionTestUtils.setField(r, "id", 77L);
            return r;
        });

        ReservationResponse dto = service.createReservation(2L, 10L, 1, "key-ok");

        assertThat(dto.id()).isEqualTo(77L);
        assertThat(dto.listingTitle()).isEqualTo("Sourdough Loaf");
        assertThat(dto.restaurantName()).isEqualTo("Golden Crust");
        assertThat(dto.qrToken()).isEqualTo("qr-123");
    }

    @Test
    void createReservationReturnsWinningReservationOnConcurrentIdempotencyRetry() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing listing = listing(10L, restaurant, "Croissant Box", Instant.now().plus(Duration.ofHours(1)));
        Reservation winner = new Reservation(
                customer, listing, 1, listing.getPrice(), "winner-qr", "same-key", PaymentMethod.CASH);
        ReflectionTestUtils.setField(winner, "id", 55L);

        when(reservationRepository.findByCustomerIdAndIdempotencyKeyWithDetails(2L, "same-key"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(winner));
        when(userRepository.findById(2L)).thenReturn(Optional.of(customer));
        when(foodListingRepository.findById(10L)).thenReturn(Optional.of(listing));
        when(foodListingRepository.decrementStockIfAvailable(eq(10L), eq(1), any())).thenReturn(1);
        when(userRepository.getReferenceById(2L)).thenReturn(customer);
        when(foodListingRepository.getReferenceById(10L)).thenReturn(listing);
        when(qrTokenGenerator.generate()).thenReturn("loser-qr");
        when(reservationRepository.saveAndFlush(any(Reservation.class)))
                .thenThrow(new DataIntegrityViolationException("uq_reservations_customer_idempotency"));

        ReservationResponse response = service.createReservation(2L, 10L, 1, "same-key");

        assertThat(response.id()).isEqualTo(55L);
        assertThat(response.qrToken()).isEqualTo("winner-qr");
        assertThat(response.listingTitle()).isEqualTo("Croissant Box");
    }

    @Test
    void createReservationReturnsWinnerWhenStockExhaustedByConcurrentIdenticalRetry() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing listing = listing(10L, restaurant, "Last Box", Instant.now().plus(Duration.ofHours(1)));
        Reservation winner = new Reservation(
                customer, listing, 1, listing.getPrice(), "winner-qr-last", "last-key", PaymentMethod.CASH);
        ReflectionTestUtils.setField(winner, "id", 66L);

        when(reservationRepository.findByCustomerIdAndIdempotencyKeyWithDetails(2L, "last-key"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(winner));
        when(userRepository.findById(2L)).thenReturn(Optional.of(customer));
        when(foodListingRepository.findById(10L)).thenReturn(Optional.of(listing));
        when(foodListingRepository.decrementStockIfAvailable(eq(10L), eq(1), any())).thenReturn(0);

        ReservationResponse response = service.createReservation(2L, 10L, 1, "last-key");

        assertThat(response.id()).isEqualTo(66L);
        assertThat(response.qrToken()).isEqualTo("winner-qr-last");
        assertThat(response.listingTitle()).isEqualTo("Last Box");
    }

    @Test
    void createReservationThrowsConflictWhenOutOfStockAndNoIdempotencyWinner() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing listing = listing(10L, restaurant, "Sold Out Box", Instant.now().plus(Duration.ofHours(1)));

        when(reservationRepository.findByCustomerIdAndIdempotencyKeyWithDetails(2L, "new-key"))
                .thenReturn(Optional.empty());
        when(userRepository.findById(2L)).thenReturn(Optional.of(customer));
        when(foodListingRepository.findById(10L)).thenReturn(Optional.of(listing));
        when(foodListingRepository.decrementStockIfAvailable(eq(10L), eq(1), any())).thenReturn(0);

        assertThatThrownBy(() -> service.createReservation(2L, 10L, 1, "new-key"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Not enough stock");
    }

    @Test
    void confirmPickupRejectsOverdueReservation() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing expiredListing = listing(10L, restaurant, "Bagels", Instant.now().minus(Duration.ofMinutes(5)));
        Reservation reservation = new Reservation(
                customer, expiredListing, 1, expiredListing.getPrice(), "qr-late", "key-late", PaymentMethod.CASH);
        ReflectionTestUtils.setField(reservation, "id", 88L);

        when(reservationRepository.findByQrTokenWithRestaurant("qr-late"))
                .thenReturn(Optional.of(reservation));

        assertThatThrownBy(() -> service.confirmPickup(1L, "qr-late"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("deadline");

        verify(reservationRepository, never()).markCompletedIfReserved(anyLong(), any());
    }

    @Test
    void confirmPickupRejectsUnapprovedRestaurant() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        Restaurant pendingRestaurant = new Restaurant(owner, "Pending Cafe", "123 St");
        ReflectionTestUtils.setField(pendingRestaurant, "id", 5L);
        FoodListing listing = listing(10L, pendingRestaurant, "Muffins", Instant.now().plus(Duration.ofHours(1)));
        Reservation reservation = new Reservation(
                customer, listing, 1, listing.getPrice(), "qr-pending", "key-p", PaymentMethod.CASH);
        ReflectionTestUtils.setField(reservation, "id", 89L);

        when(reservationRepository.findByQrTokenWithRestaurant("qr-pending"))
                .thenReturn(Optional.of(reservation));

        assertThatThrownBy(() -> service.confirmPickup(1L, "qr-pending"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("not approved");

        verify(reservationRepository, never()).markCompletedIfReserved(anyLong(), any());
    }

    @Test
    void verifyPickupReturnsItemQtyAndTotalWithoutCompleting() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing listing = listing(10L, restaurant, "Sourdough Box", Instant.now().plus(Duration.ofHours(1)));
        Reservation reservation = new Reservation(
                customer, listing, 3, new BigDecimal("49.50"), "qr-verify", "key-v", PaymentMethod.CASH);
        ReflectionTestUtils.setField(reservation, "id", 91L);

        when(reservationRepository.findByQrTokenWithRestaurant("qr-verify"))
                .thenReturn(Optional.of(reservation));

        PickupVerificationResponse response = service.verifyPickup(1L, "qr-verify");

        assertThat(response.reservationId()).isEqualTo(91L);
        assertThat(response.listingTitle()).isEqualTo("Sourdough Box");
        assertThat(response.qty()).isEqualTo(3);
        assertThat(response.unitPrice()).isEqualByComparingTo("49.50");
        assertThat(response.totalAmount()).isEqualByComparingTo("148.50");
        assertThat(response.status()).isEqualTo(ReservationStatus.RESERVED);
        verify(reservationRepository, never()).markCompletedIfReserved(anyLong(), any());
    }

    @Test
    void verifyPickupRejectsWrongOwner() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing listing = listing(10L, restaurant, "Sourdough Box", Instant.now().plus(Duration.ofHours(1)));
        Reservation reservation = new Reservation(
                customer, listing, 1, new BigDecimal("50.00"), "qr-other", "key-o", PaymentMethod.CASH);

        when(reservationRepository.findByQrTokenWithRestaurant("qr-other"))
                .thenReturn(Optional.of(reservation));

        assertThatThrownBy(() -> service.verifyPickup(888L, "qr-other"))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void verifyPickupRejectsAlreadyCompletedReservation() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing listing = listing(10L, restaurant, "Sourdough Box", Instant.now().plus(Duration.ofHours(1)));
        Reservation reservation = new Reservation(
                customer, listing, 1, new BigDecimal("50.00"), "qr-done", "key-d", PaymentMethod.CASH);
        ReflectionTestUtils.setField(reservation, "status", ReservationStatus.COMPLETED);

        when(reservationRepository.findByQrTokenWithRestaurant("qr-done"))
                .thenReturn(Optional.of(reservation));

        assertThatThrownBy(() -> service.verifyPickup(1L, "qr-done"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already completed");
    }

    @Test
    void cancelReservationRestoresStockOnlyWhenConditionalUpdateSucceeds() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = approvedRestaurant(5L, owner, admin, "Golden Crust");
        FoodListing listing = listing(10L, restaurant, "Puffs", Instant.now().plus(Duration.ofHours(1)));
        Reservation reservation = new Reservation(
                customer, listing, 2, listing.getPrice(), "qr-c", "key-c", PaymentMethod.CASH);
        ReflectionTestUtils.setField(reservation, "id", 90L);

        when(reservationRepository.findByIdWithListing(90L)).thenReturn(Optional.of(reservation));
        when(reservationRepository.markCancelledIfReserved(eq(90L), any())).thenReturn(0);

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

    private FoodListing listing(Long id, Restaurant restaurant, String title, Instant deadline) {
        FoodListing l = new FoodListing(
                restaurant,
                title,
                "Fresh surplus",
                "gluten",
                new BigDecimal("50.00"),
                5,
                deadline.minus(Duration.ofHours(3)),
                deadline);
        ReflectionTestUtils.setField(l, "id", id);
        return l;
    }
}

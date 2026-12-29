package com.lastcrumb.listing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.entity.UserRole;
import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.common.dto.PageResponse;
import com.lastcrumb.common.exception.ConflictException;
import com.lastcrumb.common.exception.ForbiddenOperationException;
import com.lastcrumb.listing.dto.CreateListingRequest;
import com.lastcrumb.listing.dto.ListingResponse;
import com.lastcrumb.listing.dto.UpdateListingRequest;
import com.lastcrumb.listing.entity.FoodListing;
import com.lastcrumb.listing.repository.FoodListingRepository;
import com.lastcrumb.reservation.entity.ReservationStatus;
import com.lastcrumb.reservation.repository.ReservationRepository;
import com.lastcrumb.restaurant.entity.Restaurant;
import com.lastcrumb.restaurant.repository.RestaurantRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class FoodListingServiceTest {

    @Mock
    private FoodListingRepository foodListingRepository;
    @Mock
    private RestaurantRepository restaurantRepository;
    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private FoodListingService service;

    @Test
    void createListingSucceedsForApprovedRestaurantOwner() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant approved = approvedRestaurant(5L, owner, admin);
        Instant prep = Instant.now().minus(Duration.ofMinutes(30));
        Instant deadline = Instant.now().plus(Duration.ofHours(2));

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(restaurantRepository.findByOwnerIdOrderByCreatedAtAsc(1L)).thenReturn(List.of(approved));
        when(foodListingRepository.saveAndFlush(any(FoodListing.class))).thenAnswer(inv -> {
            FoodListing l = inv.getArgument(0);
            ReflectionTestUtils.setField(l, "id", 10L);
            return l;
        });

        ListingResponse response = service.createListing(1L, new CreateListingRequest(
                "  Sourdough Box  ", "  Day old  ", " gluten ", new BigDecimal("60.00"), 4, prep, deadline));

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.title()).isEqualTo("Sourdough Box");
        assertThat(response.availableQty()).isEqualTo(4);
        assertThat(response.initialQty()).isEqualTo(4);
        assertThat(response.version()).isZero();
    }

    @Test
    void createListingRejectsUnapprovedRestaurant() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        Restaurant pending = new Restaurant(owner, "Pending Cafe", "Main Rd");
        ReflectionTestUtils.setField(pending, "id", 5L);

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(restaurantRepository.findByOwnerIdOrderByCreatedAtAsc(1L)).thenReturn(List.of(pending));

        assertThatThrownBy(() -> service.createListing(1L, new CreateListingRequest(
                "Box", null, null, new BigDecimal("50.00"), 2,
                Instant.now(), Instant.now().plus(Duration.ofHours(2)))))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("APPROVED");

        verify(foodListingRepository, never()).saveAndFlush(any());
    }

    @Test
    void createListingRejectsPastDeadline() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant approved = approvedRestaurant(5L, owner, admin);

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(restaurantRepository.findByOwnerIdOrderByCreatedAtAsc(1L)).thenReturn(List.of(approved));

        assertThatThrownBy(() -> service.createListing(1L, new CreateListingRequest(
                "Stale Box", null, null, new BigDecimal("30.00"), 1,
                Instant.now().minus(Duration.ofHours(3)),
                Instant.now().minus(Duration.ofMinutes(1)))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("future");
    }

    @Test
    void updateListingRejectsNonOwner() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User other = user(2L, "other@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant approved = approvedRestaurant(5L, owner, admin);
        FoodListing listing = listing(10L, approved, 5, 0L);

        when(userRepository.findById(2L)).thenReturn(Optional.of(other));
        when(foodListingRepository.findByIdWithRestaurantAndOwner(10L)).thenReturn(Optional.of(listing));

        assertThatThrownBy(() -> service.updateListing(2L, 10L, new UpdateListingRequest(
                0L, "Hijack", null, null, new BigDecimal("1.00"), 1,
                Instant.now(), Instant.now().plus(Duration.ofHours(1)))))
                .isInstanceOf(ForbiddenOperationException.class);

        verify(foodListingRepository, never()).updateIfVersionMatches(
                anyLong(), anyLong(), any(), any(), any(), any(), anyInt(), anyInt(), any(), any());
    }

    @Test
    void updateListingReturnsConflictOnStaleVersion() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant approved = approvedRestaurant(5L, owner, admin);
        FoodListing listing = listing(10L, approved, 5, 1L);
        Instant prep = Instant.now().minus(Duration.ofMinutes(15));
        Instant deadline = Instant.now().plus(Duration.ofHours(2));

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(foodListingRepository.findByIdWithRestaurantAndOwner(10L)).thenReturn(Optional.of(listing));
        when(reservationRepository.existsByListingIdAndStatus(10L, ReservationStatus.RESERVED))
                .thenReturn(false);
        when(foodListingRepository.updateIfVersionMatches(
                eq(10L), eq(0L), eq("Updated"), any(), any(), eq(new BigDecimal("45.00")),
                eq(5), eq(5), eq(prep), eq(deadline))).thenReturn(0);

        assertThatThrownBy(() -> service.updateListing(1L, 10L, new UpdateListingRequest(
                0L, "Updated", null, null, new BigDecimal("45.00"), 5, prep, deadline)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("concurrently");
    }

    @Test
    void updateListingPreservesReservedCountInInitialQty() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant approved = approvedRestaurant(5L, owner, admin);
        // initialQty=5, availableQty=3 => 2 already reserved
        FoodListing listing = listing(10L, approved, 5, 1L);
        ReflectionTestUtils.setField(listing, "availableQty", 3);
        Instant prep = listing.getPreparedAt();
        Instant deadline = listing.getPickupDeadline();

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(foodListingRepository.findByIdWithRestaurantAndOwner(10L)).thenReturn(Optional.of(listing));
        when(foodListingRepository.updateIfVersionMatches(
                eq(10L), eq(1L), eq("Restocked"), any(), any(), eq(new BigDecimal("50.00")),
                eq(7), eq(5), eq(prep), eq(deadline))).thenReturn(1);

        ListingResponse result = service.updateListing(1L, 10L, new UpdateListingRequest(
                1L, "Restocked", null, null, new BigDecimal("50.00"), 5, prep, deadline));

        verify(foodListingRepository).updateIfVersionMatches(
                eq(10L), eq(1L), eq("Restocked"), any(), any(), eq(new BigDecimal("50.00")),
                eq(7), eq(5), eq(prep), eq(deadline));
        assertThat(result).isNotNull();
    }

    @Test
    void updateListingRejectsDeadlineChangeWhenActiveReservationExists() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant approved = approvedRestaurant(5L, owner, admin);
        FoodListing listing = listing(10L, approved, 5, 1L);
        Instant shorterDeadline = listing.getPickupDeadline().minus(Duration.ofMinutes(30));

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(foodListingRepository.findByIdWithRestaurantAndOwner(10L)).thenReturn(Optional.of(listing));
        when(reservationRepository.existsByListingIdAndStatus(10L, ReservationStatus.RESERVED))
                .thenReturn(true);

        assertThatThrownBy(() -> service.updateListing(1L, 10L, new UpdateListingRequest(
                1L, "Shortened", null, null, new BigDecimal("50.00"), 5,
                listing.getPreparedAt(), shorterDeadline)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("deadline");

        verify(foodListingRepository, never()).updateIfVersionMatches(
                anyLong(), anyLong(), any(), any(), any(), any(), anyInt(), anyInt(), any(), any());
    }

    @Test
    void browseListingsReturnsPaginatedResultsForCustomer() {
        User customer = user(3L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant approved = approvedRestaurant(5L, owner, admin);
        FoodListing listing = listing(10L, approved, 3, 2L);

        when(userRepository.findById(3L)).thenReturn(Optional.of(customer));
        when(foodListingRepository.findActiveListingsForCustomers(any(), any()))
                .thenReturn(new PageImpl<>(List.of(listing), PageRequest.of(0, 10), 1));

        PageResponse<ListingResponse> result = service.browseListings(3L, PageRequest.of(0, 10));

        assertThat(result.content()).hasSize(1);
        assertThat(result.content().getFirst().title()).isEqualTo("Bakery Box");
        assertThat(result.content().getFirst().version()).isEqualTo(2L);
        assertThat(result.totalElements()).isEqualTo(1L);
    }

    @Test
    void getRestaurantMenuIncludesAvailableAndSoldOutItemsForApprovedRestaurant() {
        User customer = user(3L, "cust@example.com", UserRole.CUSTOMER);
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant approved = approvedRestaurant(5L, owner, admin);
        FoodListing available = listing(10L, approved, 3, 1L);
        FoodListing soldOut = listing(11L, approved, 2, 2L);
        ReflectionTestUtils.setField(soldOut, "availableQty", 0);

        when(userRepository.findById(3L)).thenReturn(Optional.of(customer));
        when(restaurantRepository.findById(5L)).thenReturn(Optional.of(approved));
        when(foodListingRepository.findMenuForCustomer(eq(5L), any()))
                .thenReturn(List.of(available, soldOut));

        List<ListingResponse> menu = service.getRestaurantMenu(3L, 5L);

        assertThat(menu).hasSize(2);
        assertThat(menu.get(0).availableQty()).isEqualTo(3);
        assertThat(menu.get(1).availableQty()).isZero();
    }

    private User user(Long id, String email, UserRole role) {
        User user = new User(email, "hashed", null, role);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private Restaurant approvedRestaurant(Long id, User owner, User admin) {
        Restaurant r = new Restaurant(owner, "Golden Crust", "12 Main Rd");
        ReflectionTestUtils.setField(r, "id", id);
        r.approve(admin, Instant.now().minus(Duration.ofDays(1)));
        return r;
    }

    private FoodListing listing(Long id, Restaurant restaurant, int qty, long version) {
        Instant deadline = Instant.now().plus(Duration.ofHours(2));
        FoodListing l = new FoodListing(
                restaurant, "Bakery Box", "Fresh", "gluten",
                new BigDecimal("50.00"), qty, deadline.minus(Duration.ofHours(3)), deadline);
        ReflectionTestUtils.setField(l, "id", id);
        ReflectionTestUtils.setField(l, "version", version);
        return l;
    }
}

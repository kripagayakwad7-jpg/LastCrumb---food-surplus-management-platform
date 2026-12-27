package com.lastcrumb.restaurant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.entity.UserRole;
import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.common.exception.ConflictException;
import com.lastcrumb.common.exception.ForbiddenOperationException;
import com.lastcrumb.restaurant.dto.CreateRestaurantRequest;
import com.lastcrumb.restaurant.dto.RestaurantResponse;
import com.lastcrumb.restaurant.entity.Restaurant;
import com.lastcrumb.restaurant.entity.RestaurantStatus;
import com.lastcrumb.restaurant.repository.RestaurantRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class RestaurantServiceTest {

    @Mock
    private RestaurantRepository restaurantRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private RestaurantService service;

    @Test
    void registerOutletCreatesPendingRestaurantForOwner() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(owner));
        when(restaurantRepository.existsByOwnerId(1L)).thenReturn(false);
        when(restaurantRepository.save(any(Restaurant.class))).thenAnswer(inv -> {
            Restaurant r = inv.getArgument(0);
            ReflectionTestUtils.setField(r, "id", 10L);
            return r;
        });

        RestaurantResponse response = service.registerOutlet(
                1L, new CreateRestaurantRequest("  Golden Crust  ", "  12 Main Rd  "));

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.ownerId()).isEqualTo(1L);
        assertThat(response.name()).isEqualTo("Golden Crust");
        assertThat(response.address()).isEqualTo("12 Main Rd");
        assertThat(response.status()).isEqualTo(RestaurantStatus.PENDING);
        assertThat(response.approvedById()).isNull();
    }

    @Test
    void registerOutletRejectsSecondOutletForSameOwner() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(owner));
        when(restaurantRepository.existsByOwnerId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.registerOutlet(
                1L, new CreateRestaurantRequest("Branch 2", "45 Side St")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already have a registered outlet");

        verify(restaurantRepository, never()).save(any());
    }

    @Test
    void registerOutletRejectsCustomerRole() {
        User customer = user(2L, "cust@example.com", UserRole.CUSTOMER);
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(customer));

        assertThatThrownBy(() -> service.registerOutlet(
                2L, new CreateRestaurantRequest("Fake Cafe", "1 St")))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void approveRestaurantMovesPendingToApproved() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = new Restaurant(owner, "Bakery", "Main Rd");
        ReflectionTestUtils.setField(restaurant, "id", 15L);

        when(userRepository.findById(99L)).thenReturn(Optional.of(admin));
        when(restaurantRepository.findById(15L)).thenReturn(Optional.of(restaurant));
        when(restaurantRepository.saveAndFlush(restaurant)).thenReturn(restaurant);

        RestaurantResponse response = service.approveRestaurant(99L, 15L);

        assertThat(response.status()).isEqualTo(RestaurantStatus.APPROVED);
        assertThat(response.approvedById()).isEqualTo(99L);
        assertThat(response.approvedAt()).isNotNull();
    }

    @Test
    void approveRestaurantRejectsAlreadyApprovedRestaurantWithConflict() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = new Restaurant(owner, "Bakery", "Main Rd");
        ReflectionTestUtils.setField(restaurant, "id", 15L);
        restaurant.approve(admin, Instant.now());

        when(userRepository.findById(99L)).thenReturn(Optional.of(admin));
        when(restaurantRepository.findById(15L)).thenReturn(Optional.of(restaurant));

        assertThatThrownBy(() -> service.approveRestaurant(99L, 15L))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectRestaurantMovesPendingToRejected() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User admin = user(99L, "admin@example.com", UserRole.ADMIN);
        Restaurant restaurant = new Restaurant(owner, "Bakery", "Main Rd");
        ReflectionTestUtils.setField(restaurant, "id", 16L);

        when(userRepository.findById(99L)).thenReturn(Optional.of(admin));
        when(restaurantRepository.findById(16L)).thenReturn(Optional.of(restaurant));
        when(restaurantRepository.saveAndFlush(restaurant)).thenReturn(restaurant);

        RestaurantResponse response = service.rejectRestaurant(99L, 16L);

        assertThat(response.status()).isEqualTo(RestaurantStatus.REJECTED);
        assertThat(response.approvedById()).isNull();
    }

    @Test
    void rejectRestaurantRejectsNonAdminCaller() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));

        assertThatThrownBy(() -> service.rejectRestaurant(1L, 16L))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void resubmitRestaurantMovesRejectedBackToPendingWithUpdatedDetails() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        Restaurant restaurant = new Restaurant(owner, "Old Name", "Old Address");
        ReflectionTestUtils.setField(restaurant, "id", 17L);
        restaurant.reject();

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(restaurantRepository.findById(17L)).thenReturn(Optional.of(restaurant));
        when(restaurantRepository.saveAndFlush(restaurant)).thenReturn(restaurant);

        RestaurantResponse response = service.resubmitRestaurant(
                1L, 17L, new CreateRestaurantRequest("  Fixed Bakery  ", "  New Rd 9  "));

        assertThat(response.status()).isEqualTo(RestaurantStatus.PENDING);
        assertThat(response.name()).isEqualTo("Fixed Bakery");
        assertThat(response.address()).isEqualTo("New Rd 9");
        assertThat(response.approvedAt()).isNull();
        assertThat(response.approvedById()).isNull();
    }

    @Test
    void resubmitRestaurantRejectsNonOwner() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        User other = user(2L, "other@example.com", UserRole.RESTAURANT);
        Restaurant restaurant = new Restaurant(owner, "Bakery", "Main Rd");
        ReflectionTestUtils.setField(restaurant, "id", 17L);
        restaurant.reject();

        when(userRepository.findById(2L)).thenReturn(Optional.of(other));
        when(restaurantRepository.findById(17L)).thenReturn(Optional.of(restaurant));

        assertThatThrownBy(() -> service.resubmitRestaurant(
                2L, 17L, new CreateRestaurantRequest("Hijack", "Fake St")))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void resubmitRestaurantRejectsNonRejectedStatus() {
        User owner = user(1L, "owner@example.com", UserRole.RESTAURANT);
        Restaurant restaurant = new Restaurant(owner, "Bakery", "Main Rd");
        ReflectionTestUtils.setField(restaurant, "id", 17L);

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(restaurantRepository.findById(17L)).thenReturn(Optional.of(restaurant));

        assertThatThrownBy(() -> service.resubmitRestaurant(
                1L, 17L, new CreateRestaurantRequest("New", "New Rd")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("REJECTED");
    }

    private User user(Long id, String email, UserRole role) {
        User user = new User(email, "hashed", null, role);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}

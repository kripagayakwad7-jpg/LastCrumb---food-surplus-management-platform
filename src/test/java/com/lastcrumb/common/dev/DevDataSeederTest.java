package com.lastcrumb.common.dev;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.listing.repository.FoodListingRepository;
import com.lastcrumb.restaurant.entity.Restaurant;
import com.lastcrumb.restaurant.repository.RestaurantRepository;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class DevDataSeederTest {

    @Test
    void skipsSeedingWhenDevSeedPasswordIsBlank() {
        UserRepository users = mock(UserRepository.class);
        RestaurantRepository restaurants = mock(RestaurantRepository.class);
        FoodListingRepository listings = mock(FoodListingRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);

        DevDataSeeder seeder = new DevDataSeeder(users, restaurants, listings, encoder, "");
        seeder.run(null);

        verify(users, never()).saveAndFlush(any());
        verify(restaurants, never()).saveAndFlush(any());
        verify(listings, never()).saveAndFlush(any());
    }

    @Test
    void rejectsShortDevSeedPassword() {
        DevDataSeeder seeder = new DevDataSeeder(
                mock(UserRepository.class),
                mock(RestaurantRepository.class),
                mock(FoodListingRepository.class),
                mock(PasswordEncoder.class),
                "short");

        assertThatThrownBy(() -> seeder.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("8 to 72");
    }

    @Test
    void windowsMatchKindAcrossDaytimeAndMidnightHours() {
        for (LocalTime nowIst : List.of(
                LocalTime.of(0, 30),
                LocalTime.of(2, 0),
                LocalTime.of(14, 15),
                LocalTime.of(22, 45),
                LocalTime.of(23, 55))) {
            LocalTime[] openWin = DevDataSeeder.windowFor(DevDataSeeder.SeedKind.OPEN, nowIst);
            LocalTime[] soldOutWin = DevDataSeeder.windowFor(DevDataSeeder.SeedKind.SOLD_OUT, nowIst);
            LocalTime[] closedWin = DevDataSeeder.windowFor(DevDataSeeder.SeedKind.CLOSED, nowIst);

            assertThat(Restaurant.isOpenAt(openWin[0], openWin[1], nowIst)).isTrue();
            assertThat(Restaurant.isOpenAt(soldOutWin[0], soldOutWin[1], nowIst)).isTrue();
            assertThat(Restaurant.isOpenAt(closedWin[0], closedWin[1], nowIst)).isFalse();
        }
    }
}

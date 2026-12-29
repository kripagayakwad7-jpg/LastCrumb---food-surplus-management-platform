package com.lastcrumb.common.dev;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.entity.UserRole;
import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.listing.entity.FoodListing;
import com.lastcrumb.listing.repository.FoodListingRepository;
import com.lastcrumb.restaurant.entity.Restaurant;
import com.lastcrumb.restaurant.entity.RestaurantStatus;
import com.lastcrumb.restaurant.repository.RestaurantRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds 10 invented Aurangabad outlets (5 open, 3 sold out, 2 closed) strictly under the "dev"
 * Spring profile. Idempotent: skips existing seeded outlets and refreshes only their hours and
 * pickup deadlines relative to the current time on each startup.
 */
@Component
@Profile("dev")
public class DevDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);
    private static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");
    private static final String SEED_ADMIN_EMAIL = "seed.admin@lastcrumb.dev";

    enum SeedKind {
        OPEN,
        SOLD_OUT,
        CLOSED
    }

    record SeedItem(String title, String description, String allergens, BigDecimal price, int qty) {
    }

    record SeedOutlet(
            String ownerEmail,
            String name,
            String address,
            double latitude,
            double longitude,
            SeedKind kind,
            List<SeedItem> items) {
    }

    private static final List<SeedOutlet> OUTLETS = List.of(
            // 5 OPEN outlets with available food
            new SeedOutlet("seed.owner1@lastcrumb.dev", "Annapurna Kitchen", "Nirala Bazar, Aurangabad",
                    19.8820, 75.3245, SeedKind.OPEN, List.of(
                            new SeedItem("Veg Thali", "Homestyle dal, sabzi, 3 rotis, rice", "gluten, dairy", new BigDecimal("60.00"), 5),
                            new SeedItem("Mini Thali", "Dal tadka, jeera rice, 2 rotis", "gluten, dairy", new BigDecimal("45.00"), 4),
                            new SeedItem("Dal Khichdi Bowl", "Warm moong dal khichdi with pickle", "dairy", new BigDecimal("40.00"), 3),
                            new SeedItem("Chapati Sabzi Pack", "4 wheat chapatis with seasonal sabzi", "gluten", new BigDecimal("35.00"), 6))),
            new SeedOutlet("seed.owner2@lastcrumb.dev", "Sunrise Bakery", "MG Road, Aurangabad",
                    19.8762, 75.3433, SeedKind.OPEN, List.of(
                            new SeedItem("Samosa Pack", "4 crispy potato samosas with chutney", "gluten", new BigDecimal("40.00"), 4),
                            new SeedItem("Celebration Cake", "Half kg vanilla floral cream cake", "gluten, dairy, egg", new BigDecimal("220.00"), 2),
                            new SeedItem("Bakery Box", "Assorted puffs, buns and tea cakes", "gluten, dairy", new BigDecimal("55.00"), 3))),
            new SeedOutlet("seed.owner3@lastcrumb.dev", "Deccan Spice House", "CIDCO N-5, Aurangabad",
                    19.8705, 75.3602, SeedKind.OPEN, List.of(
                            new SeedItem("Masala Samosa Box", "6 spiced samosas with tamarind dip", "gluten", new BigDecimal("55.00"), 5),
                            new SeedItem("Veg Pulao Bowl", "Fragrant basmati pulao with raita", "dairy", new BigDecimal("65.00"), 3),
                            new SeedItem("Paneer Roll Pack", "2 grilled paneer kathi rolls", "gluten, dairy", new BigDecimal("70.00"), 2))),
            new SeedOutlet("seed.owner4@lastcrumb.dev", "Gulmandi Bakehouse", "Gulmandi Market, Aurangabad",
                    19.8888, 75.3292, SeedKind.OPEN, List.of(
                            new SeedItem("Chocolate Truffle Cake", "Rich chocolate pastry box (2 slices)", "gluten, dairy, egg", new BigDecimal("95.00"), 3),
                            new SeedItem("Butter Croissant Box", "3 flaky butter croissants", "gluten, dairy", new BigDecimal("85.00"), 4),
                            new SeedItem("Garlic Bread Pack", "Toasted herb garlic bread loaf", "gluten, dairy", new BigDecimal("50.00"), 2))),
            new SeedOutlet("seed.owner5@lastcrumb.dev", "Sahyadri Tiffins", "Osmanpura, Aurangabad",
                    19.8655, 75.3298, SeedKind.OPEN, List.of(
                            new SeedItem("Special Veg Thali", "2 sabzis, varan, bhaat, 3 polis", "gluten, dairy", new BigDecimal("75.00"), 4),
                            new SeedItem("Kanda Poha Box", "Spiced flattened rice with peanuts", "peanuts", new BigDecimal("30.00"), 5),
                            new SeedItem("Sabudana Vada Pack", "4 crispy vadas with curd chutney", "peanuts, dairy", new BigDecimal("45.00"), 3))),

            // 3 SOLD_OUT outlets (open right now, all items have availableQty = 0)
            new SeedOutlet("seed.owner6@lastcrumb.dev", "Paithani Sweets", "Kranti Chowk, Aurangabad",
                    19.8732, 75.3296, SeedKind.SOLD_OUT, List.of(
                            new SeedItem("Punjabi Samosa Pack", "3 hot samosas with mint chutney", "gluten", new BigDecimal("35.00"), 3),
                            new SeedItem("Kaju Katli Box", "250g cashew fudge box", "tree nuts, dairy", new BigDecimal("180.00"), 2),
                            new SeedItem("Malai Cake Slice", "Soft saffron milk cake", "gluten, dairy", new BigDecimal("60.00"), 4))),
            new SeedOutlet("seed.owner7@lastcrumb.dev", "Bibi Cafe & Bakes", "Jubilee Park, Aurangabad",
                    19.8835, 75.3490, SeedKind.SOLD_OUT, List.of(
                            new SeedItem("Mini Cake Box", "Assorted fruit and vanilla mini cakes", "gluten, dairy, egg", new BigDecimal("140.00"), 2),
                            new SeedItem("Veg Puff Pack", "4 flaky bakery puffs", "gluten, dairy", new BigDecimal("50.00"), 4),
                            new SeedItem("Cheese Sandwich Pack", "2 toasted veg cheese sandwiches", "gluten, dairy", new BigDecimal("60.00"), 3))),
            new SeedOutlet("seed.owner8@lastcrumb.dev", "Ajanta Bites", "Connaught Place, Aurangabad",
                    19.8721, 75.3511, SeedKind.SOLD_OUT, List.of(
                            new SeedItem("Deluxe Thali", "Complete meal box with sweet", "gluten, dairy", new BigDecimal("90.00"), 3),
                            new SeedItem("Cocktail Samosa Box", "8 mini crispy samosas", "gluten", new BigDecimal("55.00"), 2),
                            new SeedItem("Rava Upma Bowl", "Warm semolina upma with chutney", "gluten, tree nuts", new BigDecimal("35.00"), 5))),

            // 2 CLOSED outlets (opening window excludes current IST time, even though food has stock)
            new SeedOutlet("seed.owner9@lastcrumb.dev", "Moonlight Bistro", "Prozone Mall Rd, Aurangabad",
                    19.8768, 75.3742, SeedKind.CLOSED, List.of(
                            new SeedItem("Evening Thali", "North Indian surplus dinner thali", "gluten, dairy", new BigDecimal("85.00"), 4),
                            new SeedItem("Cream Cake Box", "2 buttercream sponge slices", "gluten, dairy, egg", new BigDecimal("70.00"), 3),
                            new SeedItem("Paneer Puff Pack", "3 spiced paneer puffs", "gluten, dairy", new BigDecimal("60.00"), 2))),
            new SeedOutlet("seed.owner10@lastcrumb.dev", "Midnight Chai Lounge", "Garkheda, Aurangabad",
                    19.8588, 75.3499, SeedKind.CLOSED, List.of(
                            new SeedItem("Bun Maska & Samosa", "2 bun maska with 2 samosas", "gluten, dairy", new BigDecimal("50.00"), 5),
                            new SeedItem("Banana Walnut Cake", "Fresh loaf slice pack", "gluten, tree nuts, dairy", new BigDecimal("65.00"), 2),
                            new SeedItem("Aloo Paratha Pack", "2 stuffed parathas with curd", "gluten, dairy", new BigDecimal("55.00"), 3))));

    private final UserRepository userRepository;
    private final RestaurantRepository restaurantRepository;
    private final FoodListingRepository foodListingRepository;
    private final PasswordEncoder passwordEncoder;
    private final String devSeedPassword;

    public DevDataSeeder(
            UserRepository userRepository,
            RestaurantRepository restaurantRepository,
            FoodListingRepository foodListingRepository,
            PasswordEncoder passwordEncoder,
            @Value("${lastcrumb.dev-seed.password:}") String devSeedPassword) {
        this.userRepository = userRepository;
        this.restaurantRepository = restaurantRepository;
        this.foodListingRepository = foodListingRepository;
        this.passwordEncoder = passwordEncoder;
        this.devSeedPassword = devSeedPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (devSeedPassword == null || devSeedPassword.isBlank()) {
            log.warn("DevDataSeeder skipped: set DEV_SEED_PASSWORD to seed local demo outlets.");
            return;
        }
        if (devSeedPassword.length() < 8 || devSeedPassword.length() > 72) {
            throw new IllegalStateException("DEV_SEED_PASSWORD must be 8 to 72 characters");
        }

        Instant now = Instant.now();
        LocalTime nowIst = now.atZone(INDIA_ZONE).toLocalTime().truncatedTo(ChronoUnit.MINUTES);
        Instant preparedAt = now.minus(1, ChronoUnit.HOURS);
        Instant pickupDeadline = now.plus(4, ChronoUnit.HOURS);

        User seedAdmin = getOrCreateUser(SEED_ADMIN_EMAIL, UserRole.ADMIN);

        int createdOutlets = 0;
        int refreshedOutlets = 0;
        for (SeedOutlet spec : OUTLETS) {
            LocalTime[] window = windowFor(spec.kind(), nowIst);
            User owner = getOrCreateUser(spec.ownerEmail(), UserRole.RESTAURANT);
            List<Restaurant> existingOutlets = restaurantRepository.findByOwnerIdOrderByCreatedAtAsc(owner.getId());

            if (existingOutlets.isEmpty()) {
                Restaurant restaurant = new Restaurant(
                        owner,
                        spec.name(),
                        spec.address(),
                        window[0],
                        window[1],
                        spec.latitude(),
                        spec.longitude());
                restaurant.approve(seedAdmin, now);
                Restaurant saved = restaurantRepository.saveAndFlush(restaurant);
                seedItems(saved, spec, preparedAt, pickupDeadline);
                createdOutlets++;
            } else {
                // Refresh hours and pickup deadlines on seeded outlets only (never duplicate rows).
                Restaurant restaurant = existingOutlets.getFirst();
                if (restaurant.getStatus() == RestaurantStatus.APPROVED) {
                    restaurant.updateOpeningHours(window[0], window[1]);
                    restaurantRepository.saveAndFlush(restaurant);
                }
                foodListingRepository.refreshDeadlinesForRestaurant(
                        restaurant.getId(), preparedAt, pickupDeadline);
                refreshedOutlets++;
            }
        }

        log.info("DevDataSeeder complete: created={}, refreshed={} (IST now={})",
                createdOutlets, refreshedOutlets, nowIst);
    }

    static LocalTime[] windowFor(SeedKind kind, LocalTime nowIst) {
        if (kind == SeedKind.CLOSED) {
            // Window starting 2 hours ahead and lasting 4 hours always excludes nowIst (even across midnight).
            return new LocalTime[] { nowIst.plusHours(2), nowIst.plusHours(6) };
        }
        // Window spanning [now - 2h, now + 4h] always includes nowIst (even across midnight).
        return new LocalTime[] { nowIst.minusHours(2), nowIst.plusHours(4) };
    }

    private User getOrCreateUser(String email, UserRole role) {
        String normalized = User.normalizeEmail(email);
        return userRepository.findByEmailAndDeletedAtIsNull(normalized)
                .orElseGet(() -> userRepository.saveAndFlush(
                        new User(normalized, passwordEncoder.encode(devSeedPassword), null, role)));
    }

    private void seedItems(
            Restaurant restaurant, SeedOutlet spec, Instant preparedAt, Instant pickupDeadline) {
        for (SeedItem item : spec.items()) {
            FoodListing listing = new FoodListing(
                    restaurant,
                    item.title(),
                    item.description(),
                    item.allergens(),
                    item.price(),
                    item.qty(),
                    preparedAt,
                    pickupDeadline);
            FoodListing saved = foodListingRepository.saveAndFlush(listing);
            if (spec.kind() == SeedKind.SOLD_OUT) {
                foodListingRepository.markSoldOut(saved.getId());
            }
        }
    }
}

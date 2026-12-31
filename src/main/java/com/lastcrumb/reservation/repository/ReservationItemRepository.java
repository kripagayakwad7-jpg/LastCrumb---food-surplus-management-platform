package com.lastcrumb.reservation.repository;

import com.lastcrumb.reservation.entity.ReservationItem;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationItemRepository extends JpaRepository<ReservationItem, Long> {

    @Query("""
            SELECT i
            FROM ReservationItem i
            JOIN FETCH i.listing
            WHERE i.reservation.id = :reservationId
            ORDER BY i.id ASC
            """)
    List<ReservationItem> findByReservationIdWithListing(@Param("reservationId") Long reservationId);

    @Query("""
            SELECT i
            FROM ReservationItem i
            JOIN FETCH i.listing
            WHERE i.reservation.id = :reservationId
              AND i.listing.id = :listingId
            """)
    Optional<ReservationItem> findByReservationIdAndListingId(
            @Param("reservationId") Long reservationId,
            @Param("listingId") Long listingId);
}

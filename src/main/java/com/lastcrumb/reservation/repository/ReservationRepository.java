package com.lastcrumb.reservation.repository;

import com.lastcrumb.reservation.entity.Reservation;
import com.lastcrumb.reservation.entity.ReservationStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    record ExpiredCandidate(Long id, Long customerId, Long listingId, int qty) {
    }

    @Query("""
            SELECT r
            FROM Reservation r
            JOIN FETCH r.listing l
            JOIN FETCH l.restaurant
            WHERE r.customer.id = :customerId
              AND r.idempotencyKey = :idempotencyKey
            """)
    Optional<Reservation> findByCustomerIdAndIdempotencyKeyWithDetails(
            @Param("customerId") Long customerId,
            @Param("idempotencyKey") String idempotencyKey);

    @Query("""
            SELECT r
            FROM Reservation r
            JOIN FETCH r.listing l
            JOIN FETCH l.restaurant
            WHERE r.customer.id = :customerId
            ORDER BY r.createdAt DESC
            """)
    List<Reservation> findByCustomerIdWithDetails(@Param("customerId") Long customerId);

    boolean existsByListingIdAndStatus(Long listingId, ReservationStatus status);

    @Query("""
            SELECT r
            FROM Reservation r
            JOIN FETCH r.listing l
            JOIN FETCH l.restaurant rest
            JOIN FETCH rest.owner
            WHERE r.qrToken = :qrToken
            """)
    Optional<Reservation> findByQrTokenWithRestaurant(@Param("qrToken") String qrToken);

    @Query("""
            SELECT r
            FROM Reservation r
            JOIN FETCH r.listing
            WHERE r.id = :id
            """)
    Optional<Reservation> findByIdWithListing(@Param("id") Long id);

    @Query("""
            SELECT new com.lastcrumb.reservation.repository.ReservationRepository$ExpiredCandidate(
                r.id, r.customer.id, r.listing.id, r.qty
            )
            FROM Reservation r
            WHERE r.status = com.lastcrumb.reservation.entity.ReservationStatus.RESERVED
              AND r.listing.pickupDeadline <= :now
            """)
    List<ExpiredCandidate> findExpiredCandidates(@Param("now") Instant now);

    long countByCustomerIdAndStatusAndExpiredAtGreaterThanEqual(
            Long customerId, ReservationStatus status, Instant since);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Reservation r
            SET r.status = com.lastcrumb.reservation.entity.ReservationStatus.COMPLETED,
                r.paymentStatus = com.lastcrumb.reservation.entity.PaymentStatus.PAID,
                r.completedAt = :now
            WHERE r.id = :id
              AND r.status = com.lastcrumb.reservation.entity.ReservationStatus.RESERVED
            """)
    int markCompletedIfReserved(@Param("id") Long id, @Param("now") Instant now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Reservation r
            SET r.status = com.lastcrumb.reservation.entity.ReservationStatus.CANCELLED,
                r.paymentStatus = com.lastcrumb.reservation.entity.PaymentStatus.CANCELLED,
                r.cancelledAt = :now
            WHERE r.id = :id
              AND r.status = com.lastcrumb.reservation.entity.ReservationStatus.RESERVED
            """)
    int markCancelledIfReserved(@Param("id") Long id, @Param("now") Instant now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Reservation r
            SET r.status = com.lastcrumb.reservation.entity.ReservationStatus.EXPIRED,
                r.paymentStatus = com.lastcrumb.reservation.entity.PaymentStatus.CANCELLED,
                r.expiredAt = :now
            WHERE r.id = :id
              AND r.status = com.lastcrumb.reservation.entity.ReservationStatus.RESERVED
            """)
    int markExpiredIfReserved(@Param("id") Long id, @Param("now") Instant now);
}

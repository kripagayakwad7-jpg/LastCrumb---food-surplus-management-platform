package com.lastcrumb.reservation.repository;

import com.lastcrumb.reservation.entity.ExpiredReason;
import com.lastcrumb.reservation.entity.Reservation;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    record ExpiredCandidate(Long id, Long customerId) {
    }

    @Query("""
            SELECT r
            FROM Reservation r
            JOIN FETCH r.customer
            JOIN FETCH r.restaurant
            WHERE r.customer.id = :customerId
              AND r.idempotencyKey = :idempotencyKey
            """)
    Optional<Reservation> findByCustomerIdAndIdempotencyKeyWithDetails(
            @Param("customerId") Long customerId,
            @Param("idempotencyKey") String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Reservation r WHERE r.id = :id")
    Optional<Reservation> lockById(@Param("id") Long id);

    @Query("""
            SELECT r.id
            FROM Reservation r
            WHERE r.customer.id = :customerId
              AND r.status IN (
                  com.lastcrumb.reservation.entity.ReservationStatus.HELD,
                  com.lastcrumb.reservation.entity.ReservationStatus.RESERVED
              )
            """)
    Optional<Long> findActiveIdByCustomerId(@Param("customerId") Long customerId);

    @Query("""
            SELECT r.id
            FROM Reservation r
            WHERE r.customer.id = :customerId
              AND r.status = com.lastcrumb.reservation.entity.ReservationStatus.HELD
            """)
    Optional<Long> findHeldIdByCustomerId(@Param("customerId") Long customerId);

    @Query("""
            SELECT r
            FROM Reservation r
            JOIN FETCH r.customer
            JOIN FETCH r.restaurant
            WHERE r.customer.id = :customerId
              AND r.status IN (
                  com.lastcrumb.reservation.entity.ReservationStatus.HELD,
                  com.lastcrumb.reservation.entity.ReservationStatus.RESERVED
              )
            """)
    Optional<Reservation> findActiveByCustomerIdWithDetails(@Param("customerId") Long customerId);

    @Query("""
            SELECT r
            FROM Reservation r
            JOIN FETCH r.customer
            JOIN FETCH r.restaurant
            WHERE r.customer.id = :customerId
              AND r.status = com.lastcrumb.reservation.entity.ReservationStatus.HELD
            """)
    Optional<Reservation> findHeldByCustomerIdWithDetails(@Param("customerId") Long customerId);

    @Query("""
            SELECT r
            FROM Reservation r
            JOIN FETCH r.customer
            JOIN FETCH r.restaurant
            WHERE r.customer.id = :customerId
            ORDER BY r.createdAt DESC
            """)
    List<Reservation> findByCustomerIdWithDetails(@Param("customerId") Long customerId);

    @Query("""
            SELECT COUNT(i) > 0
            FROM ReservationItem i
            JOIN i.reservation r
            WHERE i.listing.id = :listingId
              AND r.status IN (
                  com.lastcrumb.reservation.entity.ReservationStatus.HELD,
                  com.lastcrumb.reservation.entity.ReservationStatus.RESERVED
              )
            """)
    boolean existsActiveByListingId(@Param("listingId") Long listingId);

    @Query("""
            SELECT r
            FROM Reservation r
            JOIN FETCH r.restaurant rest
            JOIN FETCH rest.owner
            WHERE r.qrToken = :qrToken
            """)
    Optional<Reservation> findByQrTokenWithRestaurant(@Param("qrToken") String qrToken);

    @Query("""
            SELECT r
            FROM Reservation r
            JOIN FETCH r.customer
            JOIN FETCH r.restaurant
            WHERE r.id = :id
            """)
    Optional<Reservation> findByIdWithDetails(@Param("id") Long id);

    @Query("""
            SELECT new com.lastcrumb.reservation.repository.ReservationRepository$ExpiredCandidate(
                r.id, r.customer.id
            )
            FROM Reservation r
            WHERE r.status = com.lastcrumb.reservation.entity.ReservationStatus.HELD
              AND r.holdExpiresAt <= :now
            """)
    List<ExpiredCandidate> findExpiredHoldCandidates(@Param("now") Instant now);

    @Query("""
            SELECT new com.lastcrumb.reservation.repository.ReservationRepository$ExpiredCandidate(
                r.id, r.customer.id
            )
            FROM Reservation r
            WHERE r.status = com.lastcrumb.reservation.entity.ReservationStatus.RESERVED
              AND EXISTS (
                  SELECT 1
                  FROM ReservationItem i
                  WHERE i.reservation.id = r.id
                    AND i.listing.pickupDeadline <= :now
              )
            """)
    List<ExpiredCandidate> findExpiredCandidates(@Param("now") Instant now);

    long countByCustomerIdAndStatusAndExpiredReasonAndExpiredAtGreaterThanEqual(
            Long customerId,
            com.lastcrumb.reservation.entity.ReservationStatus status,
            ExpiredReason expiredReason,
            Instant since);

    @Query("""
            SELECT r.expiredAt
            FROM Reservation r
            WHERE r.customer.id = :customerId
              AND r.status = com.lastcrumb.reservation.entity.ReservationStatus.EXPIRED
              AND r.expiredReason = :reason
              AND r.expiredAt >= :since
            ORDER BY r.expiredAt DESC
            """)
    List<Instant> findRecentExpiredAts(
            @Param("customerId") Long customerId,
            @Param("reason") ExpiredReason reason,
            @Param("since") Instant since);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Reservation r
            SET r.status = com.lastcrumb.reservation.entity.ReservationStatus.RESERVED,
                r.qrToken = :qrToken
            WHERE r.id = :id
              AND r.status = com.lastcrumb.reservation.entity.ReservationStatus.HELD
              AND r.holdExpiresAt > :now
            """)
    int markReservedIfHeld(
            @Param("id") Long id,
            @Param("qrToken") String qrToken,
            @Param("now") Instant now);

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
              AND r.status IN (
                  com.lastcrumb.reservation.entity.ReservationStatus.HELD,
                  com.lastcrumb.reservation.entity.ReservationStatus.RESERVED
              )
            """)
    int markCancelledIfActive(@Param("id") Long id, @Param("now") Instant now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Reservation r
            SET r.status = com.lastcrumb.reservation.entity.ReservationStatus.EXPIRED,
                r.paymentStatus = com.lastcrumb.reservation.entity.PaymentStatus.CANCELLED,
                r.expiredReason = com.lastcrumb.reservation.entity.ExpiredReason.HOLD_TIMEOUT,
                r.expiredAt = :now
            WHERE r.id = :id
              AND r.status = com.lastcrumb.reservation.entity.ReservationStatus.HELD
            """)
    int markExpiredIfHeld(@Param("id") Long id, @Param("now") Instant now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Reservation r
            SET r.status = com.lastcrumb.reservation.entity.ReservationStatus.EXPIRED,
                r.paymentStatus = com.lastcrumb.reservation.entity.PaymentStatus.CANCELLED,
                r.expiredReason = com.lastcrumb.reservation.entity.ExpiredReason.PICKUP_MISSED,
                r.expiredAt = :now
            WHERE r.id = :id
              AND r.status = com.lastcrumb.reservation.entity.ReservationStatus.RESERVED
            """)
    int markExpiredIfReserved(@Param("id") Long id, @Param("now") Instant now);
}

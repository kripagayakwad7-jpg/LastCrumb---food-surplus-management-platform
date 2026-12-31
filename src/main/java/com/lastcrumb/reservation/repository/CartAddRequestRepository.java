package com.lastcrumb.reservation.repository;

import com.lastcrumb.reservation.entity.CartAddRequest;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CartAddRequestRepository extends JpaRepository<CartAddRequest, Long> {

    @Query("""
            SELECT c.reservation.id
            FROM CartAddRequest c
            WHERE c.customer.id = :customerId
              AND c.idempotencyKey = :idempotencyKey
            """)
    Optional<Long> findReservationIdByCustomerIdAndIdempotencyKey(
            @Param("customerId") Long customerId,
            @Param("idempotencyKey") String idempotencyKey);
}

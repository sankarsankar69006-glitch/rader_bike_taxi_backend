
package com.example.project.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import com.example.project.entity.RideRequest;

@Repository
public interface RideRequestRepository extends JpaRepository<RideRequest, Long> {

    List<RideRequest> findByCustomerIdOrderByCreatedAtDesc(Long customerId);

    List<RideRequest> findByStatusOrderByCreatedAtDesc(String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT r
        FROM RideRequest r
        WHERE r.id = :rideId
        """)
    Optional<RideRequest> findByIdForUpdate(@Param("rideId") Long rideId);

    @Query("""
        SELECT r
        FROM RideRequest r
        WHERE r.status = 'REQUESTED'
        AND r.offeredCaptain IS NOT NULL
        AND r.offerSentAt <= :cutoff
        """)
    List<RideRequest> findExpiredOffers(
            @Param("cutoff") LocalDateTime cutoff);

    @Query("""
        SELECT r
        FROM RideRequest r
        WHERE r.status = 'REQUESTED'
        AND r.assignedCaptain IS NULL
        AND r.offeredCaptain IS NULL
        """)
    List<RideRequest> findRidesWaitingForCaptain();

    @Query("""
        SELECT COALESCE(SUM(r.finalFare), 0)
        FROM RideRequest r
        WHERE r.assignedCaptain.id = :captainId
        AND r.paymentStatus = 'PAID'
        """)
    BigDecimal getTotalCollectedEarnings(
            @Param("captainId") Long captainId);
}


package com.example.project.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.project.entity.RideDecline;

@Repository
public interface RideDeclineRepository
        extends JpaRepository<RideDecline, Long> {

    boolean existsByRideIdAndCaptainId(
            Long rideId,
            Long captainId
    );

    List<RideDecline> findByRideId(Long rideId);

    long countByRideId(Long rideId);
}

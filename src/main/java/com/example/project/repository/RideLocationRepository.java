package com.example.project.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.project.entity.RideLocation;

@Repository
public interface RideLocationRepository
        extends JpaRepository<RideLocation, Long> {

    List<RideLocation> findByRideIdOrderByRecordedAtAsc(Long rideId);
}
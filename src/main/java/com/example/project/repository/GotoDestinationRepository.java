
package com.example.project.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.project.entity.GotoDestination;

public interface GotoDestinationRepository
        extends JpaRepository<GotoDestination, Long> {

    List<GotoDestination> findByCaptain_IdOrderByCreatedAtDesc(
            Long captainId
    );

    Optional<GotoDestination> findByIdAndCaptain_Id(
            Long id,
            Long captainId
    );

    Optional<GotoDestination> findByCaptain_IdAndActiveTrue(
            Long captainId
    );

    void deleteByIdAndCaptain_Id(Long id, Long captainId);
}

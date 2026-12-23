package com.example.project.repository;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.example.project.entity.CaptainLocation;
public interface CaptainLocationRepository extends JpaRepository<CaptainLocation, Long> {
 Optional<CaptainLocation> findByUserId(Long userId);
 List<CaptainLocation> findByOnDutyTrue();
}

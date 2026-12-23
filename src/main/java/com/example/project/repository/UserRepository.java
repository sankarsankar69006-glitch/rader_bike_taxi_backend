
package com.example.project.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.project.entity.User;

public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByEmail(String email);

    boolean existsByMobileNumber(String mobileNumber);

    Optional<User> findByEmail(String email);
    Optional<User> findByMobileNumber(String mobileNumber);
    
    Optional<User> findByEmailIgnoreCase(String email);

    List<User> findByRoleAndVerificationStatus(
            String role, String verificationStatus
    );
}

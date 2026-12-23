
package com.example.project.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.project.entity.PasswordResetGrant;

public interface PasswordResetGrantRepository
        extends JpaRepository<PasswordResetGrant, Long> {

    Optional<PasswordResetGrant> findByResetToken(String resetToken);

    void deleteByMobileNumber(String mobileNumber);
}


package com.example.project.service;

import java.math.BigDecimal;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.project.entity.User;
import com.example.project.entity.Wallet;
import com.example.project.repository.UserRepository;
import com.example.project.repository.WalletRepository;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(
            UserRepository userRepository,
            WalletRepository walletRepository,
            PasswordEncoder passwordEncoder) {

        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
        this.passwordEncoder = passwordEncoder;
    }

    // CAPTAIN REGISTRATION + AUTOMATIC WALLET CREATION
    @Transactional
    public User saveUser(User user) {

        if (user.getFullName() == null || user.getFullName().isBlank()) {
            throw new RuntimeException("Full name is required!");
        }

        if (user.getEmail() == null || user.getEmail().isBlank()) {
            throw new RuntimeException("Email is required!");
        }

        if (user.getMobileNumber() == null || user.getMobileNumber().isBlank()) {
            throw new RuntimeException("Mobile number is required!");
        }

        if (user.getPassword() == null || user.getPassword().isBlank()) {
            throw new RuntimeException("Password is required!");
        }

        String email = user.getEmail().trim().toLowerCase();
        String mobile = user.getMobileNumber().trim();

        if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw new RuntimeException("Email already registered!");
        }

        if (userRepository.existsByMobileNumber(mobile)) {
            throw new RuntimeException("Mobile number already registered!");
        }

        user.setEmail(email);
        user.setMobileNumber(mobile);

        // Captain role and verification status
        user.setRole("CAPTAIN");
        user.setVerificationStatus("PENDING");

        // Encrypt password
        user.setPassword(passwordEncoder.encode(user.getPassword()));

        // Save Captain
        User savedUser = userRepository.save(user);

        // Automatically create a separate wallet
        Wallet wallet = new Wallet();
        wallet.setUser(savedUser);
        wallet.setBalance(BigDecimal.ZERO);
        wallet.setStatus("ACTIVE");

        // Wallet entity automatically generates unique QR Code ID
        walletRepository.save(wallet);

        return savedUser;
    }

    // CUSTOMER REGISTRATION
    @Transactional
    public User saveCustomer(User user) {

        if (user.getFullName() == null || user.getFullName().isBlank()) {
            throw new RuntimeException("Full name is required!");
        }

        if (user.getEmail() == null || user.getEmail().isBlank()) {
            throw new RuntimeException("Email is required!");
        }

        if (user.getMobileNumber() == null || user.getMobileNumber().isBlank()) {
            throw new RuntimeException("Mobile number is required!");
        }

        if (user.getPassword() == null || user.getPassword().isBlank()) {
            throw new RuntimeException("Password is required!");
        }

        String email = user.getEmail().trim().toLowerCase();
        String mobile = user.getMobileNumber().trim();

        if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw new RuntimeException("Email already registered! Please login.");
        }

        if (userRepository.existsByMobileNumber(mobile)) {
            throw new RuntimeException("Mobile number already registered! Please login.");
        }

        user.setEmail(email);
        user.setMobileNumber(mobile);

        user.setRole("CUSTOMER");
        user.setVerificationStatus("APPROVED");
        user.setMobileVerified(false);

        user.setPassword(passwordEncoder.encode(user.getPassword()));

        return userRepository.save(user);
    }
}

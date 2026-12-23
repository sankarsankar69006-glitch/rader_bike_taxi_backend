
package com.example.project.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.project.entity.PasswordResetOtp;
import com.example.project.entity.PasswordResetGrant;
import com.example.project.entity.User;

import com.example.project.repository.PasswordResetOtpRepository;
import com.example.project.repository.PasswordResetGrantRepository;
import com.example.project.repository.UserRepository;

@Service
public class PasswordResetService {

    private final UserRepository userRepository;
    private final PasswordResetOtpRepository otpRepository;
    private final PasswordResetGrantRepository grantRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;

    private final SecureRandom random = new SecureRandom();

    public PasswordResetService(
            UserRepository userRepository,
            PasswordResetOtpRepository otpRepository,
            PasswordResetGrantRepository grantRepository,
            EmailService emailService,
            PasswordEncoder passwordEncoder) {

        this.userRepository = userRepository;
        this.otpRepository = otpRepository;
        this.grantRepository = grantRepository;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
    }

    // EMAIL OTP
    public String sendOtp(String email) {

        if (email == null || email.isBlank()) {
            throw new RuntimeException("Email is required!");
        }

        String cleanEmail = email.trim();

        User captain = userRepository.findByEmail(cleanEmail)
                .orElseThrow(() ->
                        new RuntimeException("Email not registered!"));

        if (!"CAPTAIN".equalsIgnoreCase(captain.getRole())) {
            throw new RuntimeException("Captain account required!");
        }

        String otp = String.format("%06d",
                random.nextInt(1000000));

        otpRepository.deleteByEmail(cleanEmail);

        PasswordResetOtp resetOtp = new PasswordResetOtp();

        resetOtp.setEmail(cleanEmail);
        resetOtp.setOtp(otp);
        resetOtp.setExpiryTime(
                LocalDateTime.now().plusMinutes(5));

        otpRepository.save(resetOtp);

        emailService.sendPasswordResetOtp(cleanEmail, otp);

        return "OTP sent to your registered email!";
    }

    // EMAIL PASSWORD RESET
    @Transactional
    public String resetPassword(
            String email,
            String otp,
            String newPassword) {

        if (email == null || email.isBlank()
                || otp == null || otp.isBlank()
                || newPassword == null || newPassword.isBlank()) {

            throw new RuntimeException("All fields are required!");
        }

        String cleanEmail = email.trim();
        String cleanOtp = otp.trim();

        if (!cleanOtp.matches("\\d{6}")) {
            throw new RuntimeException(
                    "Enter a valid 6-digit OTP!");
        }

        validatePassword(newPassword);

        PasswordResetOtp savedOtp =
                otpRepository.findByEmail(cleanEmail)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Please request OTP first!"));

        if (LocalDateTime.now().isAfter(savedOtp.getExpiryTime())) {

            otpRepository.deleteByEmail(cleanEmail);

            throw new RuntimeException(
                    "OTP expired! Please request a new OTP.");
        }

        if (!savedOtp.getOtp().equals(cleanOtp)) {
            throw new RuntimeException("Invalid OTP!");
        }

        User captain = userRepository.findByEmail(cleanEmail)
                .orElseThrow(() ->
                        new RuntimeException("Captain not found!"));

        if (!"CAPTAIN".equalsIgnoreCase(captain.getRole())) {
            throw new RuntimeException("Captain account required!");
        }

        captain.setPassword(
                passwordEncoder.encode(newPassword));

        userRepository.save(captain);

        otpRepository.deleteByEmail(cleanEmail);

        return "Password reset successful!";
    }

    // MOBILE OTP - CREATE RESET TOKEN
    @Transactional
    public String createMobileResetToken(
            String verifiedIdentifier) {

        if (verifiedIdentifier == null
                || verifiedIdentifier.isBlank()) {

            throw new RuntimeException(
                    "Verified mobile number is required!");
        }

        String digits = verifiedIdentifier.replaceAll("[^0-9]", "");

        String mobileNumber;

        if (digits.length() == 12 && digits.startsWith("91")) {
            mobileNumber = "+" + digits;
        } else if (digits.length() == 10) {
            mobileNumber = "+91" + digits;
        } else {
            throw new RuntimeException(
                    "Invalid verified Indian mobile number!");
        }

        User captain = userRepository
                .findByMobileNumber(mobileNumber)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Mobile number not registered!"));

        if (!"CAPTAIN".equalsIgnoreCase(captain.getRole())) {
            throw new RuntimeException(
                    "Captain account required!");
        }

        grantRepository.deleteByMobileNumber(mobileNumber);

        String resetToken = UUID.randomUUID().toString();

        PasswordResetGrant grant = new PasswordResetGrant();

        grant.setResetToken(resetToken);
        grant.setMobileNumber(mobileNumber);
        grant.setExpiryTime(
                LocalDateTime.now().plusMinutes(10));
        grant.setUsed(false);

        grantRepository.save(grant);

        return resetToken;
    }

    // MOBILE PASSWORD RESET
    @Transactional
    public String resetMobilePassword(
            String resetToken,
            String newPassword) {

        if (resetToken == null || resetToken.isBlank()
                || newPassword == null || newPassword.isBlank()) {

            throw new RuntimeException("All fields are required!");
        }

        validatePassword(newPassword);

        PasswordResetGrant grant = grantRepository
                .findByResetToken(resetToken)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Invalid reset token!"));

        if (grant.isUsed()) {
            throw new RuntimeException(
                    "Reset token already used!");
        }

        if (LocalDateTime.now().isAfter(grant.getExpiryTime())) {
            throw new RuntimeException(
                    "Reset token expired! Verify OTP again.");
        }

        User captain = userRepository
                .findByMobileNumber(grant.getMobileNumber())
                .orElseThrow(() ->
                        new RuntimeException("Captain not found!"));

        if (!"CAPTAIN".equalsIgnoreCase(captain.getRole())) {
            throw new RuntimeException(
                    "Captain account required!");
        }

        captain.setPassword(
                passwordEncoder.encode(newPassword));

        userRepository.save(captain);

        grant.setUsed(true);
        grantRepository.save(grant);

        return "Password reset successful!";
    }

    private void validatePassword(String password) {

        if (password.length() < 8) {
            throw new RuntimeException(
                    "Password must contain at least 8 characters!");
        }
    }
}

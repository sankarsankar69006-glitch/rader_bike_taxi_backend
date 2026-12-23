
package com.example.project.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.project.service.OtpService;
import com.example.project.repository.UserRepository;

@RestController
@RequestMapping("/api/otp")
@CrossOrigin(origins = "http://localhost:5173")
public class OtpController {

    private final OtpService otpService;
    private final UserRepository userRepository;

    public OtpController(
            OtpService otpService,
            UserRepository userRepository) {
        this.otpService = otpService;
        this.userRepository = userRepository;
    }

    @PostMapping("/send")
    public ResponseEntity<?> sendOtp(
            @RequestBody Map<String, String> request) {

        String mobileNumber = request.get("mobileNumber");

        if (mobileNumber == null || mobileNumber.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Mobile number required!"));
        }

        if (!userRepository.findByMobileNumber(mobileNumber).isPresent()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Mobile number not registered!"));
        }

        String otp = otpService.generateOtp(mobileNumber);

        // Development testing only. Production-ல் SMS provider பயன்படுத்த வேண்டும்.
        return ResponseEntity.ok(Map.of(
                "message", "OTP generated successfully!",
                "otp", otp
        ));
    }

    @PostMapping("/verify")
    public ResponseEntity<?> verifyOtp(
            @RequestBody Map<String, String> request) {

        String mobileNumber = request.get("mobileNumber");
        String otp = request.get("otp");

        if (mobileNumber == null || otp == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Mobile number and OTP required!"));
        }

        try {
            boolean verified = otpService.verifyOtp(mobileNumber, otp);

            if (!verified) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message", "Invalid OTP!"));
            }

            return ResponseEntity.ok(Map.of(
                    "message", "Mobile number verified successfully!"
            ));

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));
        }
    }
}

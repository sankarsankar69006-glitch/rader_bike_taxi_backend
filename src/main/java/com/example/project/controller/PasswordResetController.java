
package com.example.project.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.project.service.PasswordResetService;
import com.example.project.service.Msg91Service;

@RestController
@RequestMapping("/api/password")
@CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
public class PasswordResetController {

    private final PasswordResetService passwordResetService;
    private final Msg91Service msg91Service;

    public PasswordResetController(
            PasswordResetService passwordResetService,
            Msg91Service msg91Service) {

        this.passwordResetService = passwordResetService;
        this.msg91Service = msg91Service;
    }

    // EMAIL OTP
    @PostMapping("/send-otp")
    public ResponseEntity<?> sendOtp(
            @RequestBody Map<String, String> request) {

        try {
            String message =
                    passwordResetService.sendOtp(request.get("email"));

            return ResponseEntity.ok(Map.of("message", message));

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));
        }
    }

    // EMAIL PASSWORD RESET
    @PostMapping("/reset")
    public ResponseEntity<?> resetPassword(
            @RequestBody Map<String, String> request) {

        try {
            String message = passwordResetService.resetPassword(
                    request.get("email"),
                    request.get("otp"),
                    request.get("newPassword")
            );

            return ResponseEntity.ok(Map.of("message", message));

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));
        }
    }

    // MOBILE OTP TOKEN VERIFICATION
    @PostMapping("/mobile/verify-token")
    public ResponseEntity<?> verifyMobileToken(
            @RequestBody Map<String, String> request) {

        try {
            String accessToken = request.get("accessToken");

            // Verify token directly with MSG91
            String verifiedIdentifier =
                    msg91Service.verifyAccessToken(accessToken);

            // Create temporary password reset grant
            String resetToken =
                    passwordResetService.createMobileResetToken(
                            verifiedIdentifier
                    );

            return ResponseEntity.ok(
                    Map.of(
                            "message", "Mobile OTP verified successfully!",
                            "resetToken", resetToken
                    )
            );

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));
        }
    }

    // MOBILE PASSWORD RESET
    @PostMapping("/mobile/reset")
    public ResponseEntity<?> resetMobilePassword(
            @RequestBody Map<String, String> request) {

        try {
            String message =
                    passwordResetService.resetMobilePassword(
                            request.get("resetToken"),
                            request.get("newPassword")
                    );

            return ResponseEntity.ok(
                    Map.of("message", message)
            );

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));
        }
    }
}

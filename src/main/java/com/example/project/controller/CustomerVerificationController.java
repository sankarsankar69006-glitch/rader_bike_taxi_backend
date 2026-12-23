
package com.example.project.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.project.entity.Customer;
import com.example.project.service.CustomerService;
import com.example.project.service.Msg91Service;

@RestController
@RequestMapping("/api/users/customer")
public class CustomerVerificationController {

    private final Msg91Service msg91Service;
    private final CustomerService customerService;

    public CustomerVerificationController(
            Msg91Service msg91Service,
            CustomerService customerService) {
        this.msg91Service = msg91Service;
        this.customerService = customerService;
    }

    // CUSTOMER REGISTRATION OTP VERIFICATION
    @PostMapping("/verify-mobile")
    public ResponseEntity<?> verifyAndRegisterCustomer(
            @RequestBody Map<String, String> request) {

        try {
            String accessToken = request.get("accessToken");
            String mobileNumber = request.get("mobileNumber");

            if (accessToken == null || accessToken.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message",
                                "OTP access token is required!"));
            }

            if (mobileNumber == null || mobileNumber.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message",
                                "Mobile number is required!"));
            }

            String verifiedMobile =
                    msg91Service.verifyAccessToken(accessToken);

            String verifiedDigits = normalizeMobile(verifiedMobile);
            String registeredDigits = normalizeMobile(mobileNumber);

            if (verifiedDigits == null
                    || registeredDigits == null
                    || !verifiedDigits.equals(registeredDigits)) {

                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("message",
                                "OTP verification failed. Mobile number mismatch!"));
            }

            Customer customer = new Customer();

            customer.setFullName(request.get("fullName"));
            customer.setEmail(request.get("email"));
            customer.setMobileNumber(mobileNumber);
            customer.setPassword(request.get("password"));
            customer.setGender(request.get("gender"));
            customer.setEmergencyContact(
                    request.get("emergencyContact"));

            Customer savedCustomer =
                    customerService.registerVerifiedCustomer(customer);

            return ResponseEntity.ok(Map.of(
                    "status", "SUCCESS",
                    "message", "Mobile verified and registration successful!",
                    "customerId", savedCustomer.getId(),
                    "customerName", savedCustomer.getFullName(),
                    "mobileVerified", savedCustomer.isMobileVerified()
            ));

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));
        }
    }

    // CUSTOMER FORGOT PASSWORD - OTP VERIFICATION + PASSWORD RESET
    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotCustomerPassword(
            @RequestBody Map<String, String> request) {

        try {
            String accessToken = request.get("accessToken");
            String mobileNumber = request.get("mobileNumber");
            String newPassword = request.get("newPassword");

            if (accessToken == null || accessToken.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message",
                                "OTP access token is required!"));
            }

            if (mobileNumber == null || mobileNumber.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message",
                                "Mobile number is required!"));
            }

            if (newPassword == null || newPassword.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message",
                                "New password is required!"));
            }

            if (newPassword.length() < 8) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message",
                                "Password must contain at least 8 characters!"));
            }

            // Verify OTP access token with MSG91
            String verifiedMobile =
                    msg91Service.verifyAccessToken(accessToken);

            String verifiedDigits = normalizeMobile(verifiedMobile);
            String requestedDigits = normalizeMobile(mobileNumber);

            if (verifiedDigits == null
                    || requestedDigits == null
                    || !verifiedDigits.equals(requestedDigits)) {

                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("message",
                                "OTP verification failed. Mobile number mismatch!"));
            }

            // Reset password only after successful OTP verification
            customerService.resetCustomerPassword(
                    requestedDigits, newPassword);

            return ResponseEntity.ok(Map.of(
                    "status", "SUCCESS",
                    "message", "Password reset successful!"
            ));

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));
        }
    }

    private String normalizeMobile(String mobile) {

        if (mobile == null || mobile.isBlank()) {
            return null;
        }

        String digits = mobile.replaceAll("\\D", "");

        if (digits.length() == 12 && digits.startsWith("91")) {
            digits = digits.substring(2);
        }

        if (digits.length() != 10) {
            return null;
        }

        return digits;
    }
}

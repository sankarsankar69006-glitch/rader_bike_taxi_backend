
package com.example.project.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.project.entity.User;
import com.example.project.service.UserService;
import com.example.project.service.AuthService;

import java.util.Map;
import com.example.project.entity.Customer;
import com.example.project.service.CustomerService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.security.core.context.SecurityContextHolder;

@RestController
@RequestMapping("/api/users")
public class AuthController {

    private final UserService userService;
    private final AuthService authService;
    private final CustomerService customerService;

    public AuthController(
            UserService userService,
            AuthService authService,
            CustomerService customerService) {

        this.userService = userService;
        this.authService = authService;
        this.customerService = customerService;
    }

    // Captain Signup
    @PostMapping("/signup")
    public ResponseEntity<?> signup(@RequestBody User user) {
        try {
            User savedUser = userService.saveUser(user);

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(Map.of(
                            "id", savedUser.getId(),
                            "fullName", savedUser.getFullName(),
                            "message", "Captain registration successful!"
                    ));

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));
        }
    }

    // Customer Signup
    @PostMapping("/customer/signup")
    public ResponseEntity<?> customerSignup(@RequestBody Customer customer) {
        try {
            Customer savedCustomer =
                    customerService.registerCustomer(customer);

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(Map.of(
                            "id", savedCustomer.getId(),
                            "fullName", savedCustomer.getFullName(),
                            "message", "Customer registration successful!"
                    ));

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));
        }
    }
    // Captain Login
    @PostMapping("/login")
    public ResponseEntity<?> captainLogin(
            @RequestBody Map<String, String> request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {

        try {
            String mobileNumber = request.get("mobileNumber");
            String password = request.get("password");

            if (mobileNumber == null || mobileNumber.isBlank()
                    || password == null || password.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message",
                                "Mobile number and password required!"));
            }

            Map<String, Object> result = authService.captainLogin(
                    mobileNumber, password, httpRequest, httpResponse);

            return ResponseEntity.ok(result);

        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", e.getMessage()));
        }
    }

    // Customer Login

@PostMapping("/customer/login")
public ResponseEntity<?> customerLogin(
        @RequestBody Map<String, String> request,
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse) {
    try {
        String identifier = request.get("mobileNumber");

        if (identifier == null || identifier.isBlank()) {
            identifier = request.get("email");
        }

        String password = request.get("password");

        if (identifier == null || identifier.isBlank()
                || password == null || password.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message",
                            "Mobile number/email and password required!"));
        }

        Map<String, Object> result = authService.customerLogin(
                identifier.trim(), password, httpRequest, httpResponse);

        return ResponseEntity.ok(result);

    } catch (RuntimeException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("message", e.getMessage()));
    }
}

    // Logout
    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);

        if (session != null) {
            session.invalidate();
        }

        SecurityContextHolder.clearContext();

        return ResponseEntity.ok(
                Map.of("message", "Logged out successfully"));
    }
}

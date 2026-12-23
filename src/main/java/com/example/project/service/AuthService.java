
package com.example.project.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;

import com.example.project.entity.User;
import com.example.project.entity.Customer;
import com.example.project.repository.UserRepository;
import com.example.project.repository.CustomerRepository;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final CustomerRepository customerRepository;

    public AuthService(
            UserRepository userRepository,
            CustomerRepository customerRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            SecurityContextRepository securityContextRepository) {

        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
    }

    // CAPTAIN LOGIN
    public Map<String, Object> captainLogin(
            String mobileNumber,
            String password,
            HttpServletRequest request,
            HttpServletResponse response) {

        User captain = userRepository.findByMobileNumber(mobileNumber)
                .orElseThrow(() ->
                        new RuntimeException("Mobile number not registered!"));

        if (!passwordEncoder.matches(password, captain.getPassword())) {
            throw new RuntimeException("Invalid password!");
        }

        if (!"CAPTAIN".equals(captain.getRole())) {
            throw new RuntimeException("Captain account required!");
        }

        Map<String, Object> result = new HashMap<>();

        if ("PENDING".equals(captain.getVerificationStatus())) {

            Authentication pendingAuthentication =
                    authenticationManager.authenticate(
                            new UsernamePasswordAuthenticationToken(
                                    captain.getEmail(), password));

            SecurityContext pendingContext =
                    SecurityContextHolder.createEmptyContext();

            pendingContext.setAuthentication(pendingAuthentication);
            SecurityContextHolder.setContext(pendingContext);

            securityContextRepository.saveContext(
                    pendingContext, request, response);

            result.put("status", "PENDING");
            result.put("message",
                    "Your documents are waiting for admin approval!");
            result.put("fullName", captain.getFullName());

            return result;
        }

        if ("REJECTED".equals(captain.getVerificationStatus())) {

            Authentication rejectedAuthentication =
                    authenticationManager.authenticate(
                            new UsernamePasswordAuthenticationToken(
                                    captain.getEmail(), password));

            SecurityContext rejectedContext =
                    SecurityContextHolder.createEmptyContext();

            rejectedContext.setAuthentication(rejectedAuthentication);
            SecurityContextHolder.setContext(rejectedContext);

            securityContextRepository.saveContext(
                    rejectedContext, request, response);

            result.put("status", "REJECTED");
            result.put("message", "Your application was rejected.");
            result.put("rejectionReason", captain.getRejectionReason());

            return result;
        }

        if (!"APPROVED".equals(captain.getVerificationStatus())) {
            throw new RuntimeException("Invalid verification status!");
        }

        Authentication authentication =
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(
                                captain.getEmail(), password));

        SecurityContext context =
                SecurityContextHolder.createEmptyContext();

        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);

        securityContextRepository.saveContext(
                context, request, response);

        result.put("status", "APPROVED");
        result.put("message", "Captain login successful!");
        result.put("fullName", captain.getFullName());

        return result;
    }

    // CUSTOMER LOGIN
    public Map<String, Object> customerLogin(
            String identifier,
            String password,
            HttpServletRequest request,
            HttpServletResponse response) {

        Customer customer;

        if (identifier.contains("@")) {

            customer = customerRepository
                    .findByEmailIgnoreCase(identifier.trim())
                    .orElseThrow(() ->
                            new RuntimeException(
                                    "Customer email not registered!"));

        } else {

            customer = customerRepository
                    .findByMobileNumber(identifier.trim())
                    .orElseThrow(() ->
                            new RuntimeException(
                                    "Customer mobile number not registered!"));
        }

        if (!passwordEncoder.matches(
                password, customer.getPassword())) {

            throw new RuntimeException("Invalid password!");
        }

        // OTP verification check
        if (!customer.isMobileVerified()) {
            throw new RuntimeException(
                    "Please verify your mobile number through OTP before login!");
        }

        Authentication authentication =
                new UsernamePasswordAuthenticationToken(
                        customer.getEmail(),
                        null,
                        List.of(
                                new SimpleGrantedAuthority("ROLE_CUSTOMER")));

        SecurityContext context =
                SecurityContextHolder.createEmptyContext();

        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);

        securityContextRepository.saveContext(
                context, request, response);

        Map<String, Object> result = new HashMap<>();

        result.put("status", "APPROVED");
        result.put("message", "Customer login successful!");
        result.put("id", customer.getId());
        result.put("fullName", customer.getFullName());
        result.put("role", "CUSTOMER");

        return result;
    }
}

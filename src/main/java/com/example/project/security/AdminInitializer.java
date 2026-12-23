
package com.example.project.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.example.project.entity.User;
import com.example.project.repository.UserRepository;

@Component
public class AdminInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${rader.admin.email}")
    private String adminEmail;

    @Value("${rader.admin.password:}")
    private String adminPassword;

    public AdminInitializer(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {

        var existingUser = userRepository.findByEmail(adminEmail);

        if (existingUser.isPresent()) {

            if ("ADMIN".equals(existingUser.get().getRole())) {
                System.out.println("Admin account already exists.");
                return;
            }

            throw new IllegalStateException(
                "Admin email already belongs to a non-admin account."
            );
        }

        if (adminPassword == null || adminPassword.isBlank()) {
            System.out.println(
                "Admin account not created. Password is not configured."
            );
            return;
        }

        User admin = new User();
        admin.setFullName("RADER Admin");
        admin.setEmail(adminEmail);
        admin.setPassword(passwordEncoder.encode(adminPassword));
        admin.setRole("ADMIN");
        admin.setVerificationStatus("APPROVED");
        admin.setMobileVerified(true);

        userRepository.save(admin);

        System.out.println("RADER Admin account created successfully.");
    }
}

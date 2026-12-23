
package com.example.project.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.project.entity.Customer;
import com.example.project.repository.CustomerRepository;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;

    public CustomerService(CustomerRepository customerRepository,
                           PasswordEncoder passwordEncoder) {
        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
    }

    // Existing registration method - kept for compatibility
    @Transactional
    public Customer registerCustomer(Customer customer) {
        return saveCustomer(customer, false);
    }

    // New method - save customer only after OTP verification
    @Transactional
    public Customer registerVerifiedCustomer(Customer customer) {
        return saveCustomer(customer, true);
    }

    private Customer saveCustomer(Customer customer, boolean verified) {

        if (customer.getFullName() == null
                || customer.getFullName().isBlank()) {
            throw new RuntimeException("Full name is required!");
        }

        if (customer.getEmail() == null
                || customer.getEmail().isBlank()) {
            throw new RuntimeException("Email is required!");
        }

        if (customer.getMobileNumber() == null
                || customer.getMobileNumber().isBlank()) {
            throw new RuntimeException("Mobile number is required!");
        }

        if (customer.getPassword() == null
                || customer.getPassword().isBlank()) {
            throw new RuntimeException("Password is required!");
        }

        if (customer.getGender() == null
                || customer.getGender().isBlank()) {
            throw new RuntimeException("Please select your gender!");
        }

        if (customer.getEmergencyContact() != null
                && !customer.getEmergencyContact().isBlank()
                && !customer.getEmergencyContact().matches("\\d{10}")) {
            throw new RuntimeException(
                    "Enter a valid 10-digit emergency contact!");
        }

        String email = customer.getEmail().trim().toLowerCase();
        String mobile = customer.getMobileNumber().trim();

        if (customerRepository.existsByEmailIgnoreCase(email)) {
            throw new RuntimeException(
                    "Email already registered! Please login.");
        }

        if (customerRepository.existsByMobileNumber(mobile)) {
            throw new RuntimeException(
                    "Mobile number already registered! Please login.");
        }

        customer.setEmail(email);
        customer.setMobileNumber(mobile);
        customer.setGender(customer.getGender().trim().toUpperCase());

        if (customer.getEmergencyContact() != null) {
            customer.setEmergencyContact(
                    customer.getEmergencyContact().trim());
        }

        customer.setPassword(
                passwordEncoder.encode(customer.getPassword()));

        customer.setMobileVerified(verified);

        return customerRepository.save(customer);
    }

    @Transactional
    public Customer verifyCustomerMobile(String mobileNumber) {

        if (mobileNumber == null || mobileNumber.isBlank()) {
            throw new RuntimeException("Mobile number is required!");
        }

        Customer customer = customerRepository
                .findByMobileNumber(mobileNumber.trim())
                .orElseThrow(() ->
                        new RuntimeException("Customer not found!"));

        customer.setMobileVerified(true);

        return customerRepository.save(customer);
    }
 // Reset customer password after OTP verification
    @Transactional
    public void resetCustomerPassword(String mobileNumber, String newPassword) {

        if (mobileNumber == null || mobileNumber.isBlank()) {
            throw new RuntimeException("Mobile number is required!");
        }

        if (newPassword == null || newPassword.isBlank()) {
            throw new RuntimeException("New password is required!");
        }

        Customer customer = customerRepository
                .findByMobileNumber(mobileNumber.trim())
                .orElseThrow(() ->
                        new RuntimeException("Customer not found!"));

        if (!customer.isMobileVerified()) {
            throw new RuntimeException(
                    "Mobile number is not verified!");
        }

        customer.setPassword(
                passwordEncoder.encode(newPassword));

        customerRepository.save(customer);
    }
}

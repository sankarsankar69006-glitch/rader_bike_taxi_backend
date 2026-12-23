
package com.example.project.service;

import java.security.SecureRandom;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.example.project.entity.User;
import com.example.project.repository.UserRepository;

@Service
public class OtpService {

    private final UserRepository userRepository;

    private final SecureRandom random = new SecureRandom();

    private final Map<String, String> otpStorage =
            new ConcurrentHashMap<>();

    public OtpService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public String generateOtp(String mobileNumber) {

        String otp = String.format("%06d",
                random.nextInt(1000000));

        otpStorage.put(mobileNumber, otp);

        return otp;
    }

    public boolean verifyOtp(String mobileNumber, String otp) {

        String savedOtp = otpStorage.get(mobileNumber);

        if (savedOtp == null || !savedOtp.equals(otp)) {
            return false;
        }

        User user = userRepository.findByMobileNumber(mobileNumber)
                .orElseThrow(() ->
                        new RuntimeException("Mobile number not registered!"));

        user.setMobileVerified(true);
        userRepository.save(user);

        otpStorage.remove(mobileNumber);

        return true;
    }
}

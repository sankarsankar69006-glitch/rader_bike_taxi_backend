
package com.example.project.service;

import java.util.Locale;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.example.project.entity.User;
import com.example.project.repository.UserRepository;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username)
            throws UsernameNotFoundException {

        String login = username.trim();

        User user = userRepository
                .findByEmailIgnoreCase(login)
                .or(() -> userRepository.findByMobileNumber(login))
                .orElseThrow(() ->
                        new UsernameNotFoundException("User not found!")
                );

        String role = user.getRole()
                .trim()
                .toUpperCase(Locale.ROOT)
                .replace("ROLE_", "");

        return org.springframework.security.core.userdetails.User
                .withUsername(user.getEmail())
                .password(user.getPassword())
                .roles(role)
                .build();
    }
}


package com.example.project.controller;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.project.entity.User;
import com.example.project.entity.Wallet;
import com.example.project.entity.WalletTransaction;
import com.example.project.repository.UserRepository;
import com.example.project.service.WalletService;

@RestController
@RequestMapping("/api/captain/wallet")
public class WalletController {

    private final WalletService walletService;
    private final UserRepository userRepository;

    public WalletController(
            WalletService walletService,
            UserRepository userRepository) {
        this.walletService = walletService;
        this.userRepository = userRepository;
    }

    private User getLoggedInCaptain(Authentication authentication) {

        if (authentication == null || !authentication.isAuthenticated()) {
            throw new RuntimeException("Please login first!");
        }

        User user = userRepository
                .findByEmailIgnoreCase(authentication.getName())
                .orElseThrow(() -> new RuntimeException("User not found!"));

        if (!"CAPTAIN".equalsIgnoreCase(user.getRole())) {
            throw new RuntimeException("Captain access only!");
        }

        return user;
    }

    @GetMapping
    public ResponseEntity<?> getWallet(Authentication authentication) {

        User user = getLoggedInCaptain(authentication);

        Wallet wallet = walletService.getWallet(user.getId());

        WalletResponse response = new WalletResponse(
                wallet.getId(),
                wallet.getBalance(),
                wallet.getQrCodeId(),
                wallet.getStatus(),
                wallet.getCreatedAt()
        );

        return ResponseEntity.ok(response);
    }

    @GetMapping("/transactions")
    public ResponseEntity<?> getTransactions(Authentication authentication) {

        User user = getLoggedInCaptain(authentication);

        List<WalletTransaction> transactions =
                walletService.getTransactions(user.getId());

        List<TransactionResponse> response = transactions.stream()
                .map(transaction -> new TransactionResponse(
                        transaction.getId(),
                        transaction.getType(),
                        transaction.getAmount(),
                        transaction.getReferenceId(),
                        transaction.getDescription(),
                        transaction.getCreatedAt()
                ))
                .toList();

        return ResponseEntity.ok(response);
    }

    public record WalletResponse(
            Long walletId,
            BigDecimal balance,
            String qrCodeId,
            String status,
            LocalDateTime createdAt
    ) {}

    public record TransactionResponse(
            Long transactionId,
            String type,
            BigDecimal amount,
            String referenceId,
            String description,
            LocalDateTime createdAt
    ) {}
}

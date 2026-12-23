
package com.example.project.service;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.project.entity.Wallet;
import com.example.project.entity.WalletTransaction;
import com.example.project.repository.WalletRepository;
import com.example.project.repository.WalletTransactionRepository;

@Service
public class WalletService {

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository transactionRepository;

    public WalletService(
            WalletRepository walletRepository,
            WalletTransactionRepository transactionRepository) {

        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
    }

    // Get Captain Wallet
    @Transactional(readOnly = true)
    public Wallet getWallet(Long userId) {

        return walletRepository.findByUserId(userId)
                .orElseThrow(() ->
                    new RuntimeException("Wallet not found!"));
    }

    // Get Transaction History
    @Transactional(readOnly = true)
    public List<WalletTransaction> getTransactions(Long userId) {

        Wallet wallet = getWallet(userId);

        return transactionRepository
                .findByWalletIdOrderByCreatedAtDesc(wallet.getId());
    }

    // Credit only after verified payment
    @Transactional
    public Wallet creditVerifiedPayment(
            Long userId,
            BigDecimal amount,
            String paymentReference) {

        validateAmount(amount);

        if (paymentReference == null || paymentReference.isBlank()) {
            throw new RuntimeException("Payment reference is required!");
        }

        if (transactionRepository.existsByReferenceId(paymentReference)) {
            throw new RuntimeException("Payment already processed!");
        }

        Wallet wallet = walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() ->
                    new RuntimeException("Wallet not found!"));

        if (!"ACTIVE".equals(wallet.getStatus())) {
            throw new RuntimeException("Wallet is not active!");
        }

        wallet.setBalance(wallet.getBalance().add(amount));

        WalletTransaction transaction = new WalletTransaction();
        transaction.setWallet(wallet);
        transaction.setType("CREDIT");
        transaction.setAmount(amount);
        transaction.setReferenceId(paymentReference);
        transaction.setDescription("Verified payment added to wallet");

        walletRepository.save(wallet);
        transactionRepository.save(transaction);

        return wallet;
    }

    // Debit GST after a completed ride
    @Transactional
    public Wallet debitRideGst(
            Long userId,
            BigDecimal gstAmount,
            String rideReference) {

        validateAmount(gstAmount);

        if (rideReference == null || rideReference.isBlank()) {
            throw new RuntimeException("Ride reference is required!");
        }

        String transactionReference = "GST-" + rideReference;

        if (transactionRepository.existsByReferenceId(transactionReference)) {
            throw new RuntimeException("GST already debited for this ride!");
        }

        Wallet wallet = walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() ->
                    new RuntimeException("Wallet not found!"));

        if (!"ACTIVE".equals(wallet.getStatus())) {
            throw new RuntimeException("Wallet is not active!");
        }

        if (wallet.getBalance().compareTo(gstAmount) < 0) {
            throw new RuntimeException("Insufficient wallet balance!");
        }

        wallet.setBalance(wallet.getBalance().subtract(gstAmount));

        WalletTransaction transaction = new WalletTransaction();
        transaction.setWallet(wallet);
        transaction.setType("DEBIT");
        transaction.setAmount(gstAmount);
        transaction.setReferenceId(transactionReference);
        transaction.setDescription("GST debit for completed ride");

        walletRepository.save(wallet);
        transactionRepository.save(transaction);

        return wallet;
    }

    private void validateAmount(BigDecimal amount) {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("Amount must be greater than zero!");
        }

        if (amount.scale() > 2) {
            throw new RuntimeException("Amount cannot have more than 2 decimal places!");
        }
    }
}

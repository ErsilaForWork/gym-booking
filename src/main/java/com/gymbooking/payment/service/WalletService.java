package com.gymbooking.payment.service;

import com.gymbooking.payment.model.WalletEntity;
import com.gymbooking.payment.model.WalletOperationEntity;
import com.gymbooking.payment.repository.WalletRepository;
import com.gymbooking.payment.repository.WalletOperationRepository;
import com.gymbooking.payment.dto.WalletRequest;

import com.gymbooking.auth.exception.EmailNotVerifiedException;
import com.gymbooking.auth.model.*;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.exception.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WalletService {
    private final UserRepository users;
    private final WalletRepository wallets;
    private final WalletOperationRepository operations;
    private final Clock clock;

    public record Balance(BigDecimal balance, String currency) { }
    public record Receipt(UUID requestId, String kind, BigDecimal amount, BigDecimal balanceAfter, String currency, Instant createdAt) { }

    @Transactional(readOnly = true)
    public Balance balance(User user) {
        requireRole(user, UserRole.STUDENT, UserRole.TRAINER);
        return new Balance(wallets.findById(user.getId()).map(WalletEntity::getBalance).orElse(Money.ZERO), "KZT");
    }

    @Transactional
    public Receipt topUp(User student, WalletRequest request) {
        requireRole(student, UserRole.STUDENT);
        return change(student.getId(), request, "TOP_UP");
    }

    @Transactional
    public Receipt withdraw(User trainer, WalletRequest request) {
        requireRole(trainer, UserRole.TRAINER);
        return change(trainer.getId(), request, "WITHDRAWAL");
    }

    private Receipt change(long id, WalletRequest request, String kind) {
        BigDecimal amount = Money.amount(request.amount(), "amount", true);
        if (request.requestId() == null) throw new RequestValidationException("requestId", "must be a UUID");
        // The user exists before their first wallet, so this also serializes wallet creation.
        users.findLockedById(id).orElseThrow(() -> new EntityNotFoundException("User", id));
        var previous = operations.findByUserIdAndRequestId(id, request.requestId());
        if (previous.isPresent()) {
            var op = previous.get();
            if (!kind.equals(op.getKind()) || amount.compareTo(op.getAmount()) != 0) {
                throw new ConflictException("IDEMPOTENCY_CONFLICT", "This requestId was used with another operation or amount.");
            }
            return receipt(op);
        }
        WalletEntity wallet = kind.equals("TOP_UP") ? wallet(id) : wallets.findById(id)
                .orElseThrow(() -> new ConflictException("INSUFFICIENT_FUNDS", "The wallet has insufficient funds."));
        if (kind.equals("TOP_UP")) {
            wallet.credit(amount);
        } else {
            wallet.debit(amount);
        }
        return receipt(operations.save(WalletOperationEntity.builder().userId(id).requestId(request.requestId())
                .kind(kind).amount(amount).balanceAfter(wallet.getBalance())
                .createdAt(clock.instant().truncatedTo(ChronoUnit.MICROS)).build()));
    }

    // Internal callers must hold the user's write lock for their entire transaction.
    @Transactional(propagation = Propagation.MANDATORY)
    public void debitLocked(long id, BigDecimal amount) {
        if (amount.signum() == 0) return;
        wallets.findById(id).orElseThrow(() -> new ConflictException("INSUFFICIENT_FUNDS", "The wallet has insufficient funds."))
                .debit(amount);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void creditLocked(long id, BigDecimal amount) {
        if (amount.signum() > 0) wallet(id).credit(amount);
    }

    private WalletEntity wallet(long id) {
        return wallets.findById(id).orElseGet(() -> wallets.save(WalletEntity.builder().userId(id).build()));
    }

    private static Receipt receipt(WalletOperationEntity op) {
        return new Receipt(op.getRequestId(), op.getKind(), op.getAmount(), op.getBalanceAfter(), "KZT", op.getCreatedAt());
    }

    public static void requireRole(User user, UserRole... roles) {
        if (!user.isVerified()) throw new EmailNotVerifiedException();
        for (var role : roles) if (user.getRole() == role) return;
        throw new ForbiddenException("ACCESS_DENIED", "Your role cannot perform this wallet or booking operation.");
    }
}

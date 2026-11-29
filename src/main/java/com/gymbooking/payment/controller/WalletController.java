package com.gymbooking.payment.controller;

import com.gymbooking.payment.service.WalletService;
import com.gymbooking.payment.dto.WalletRequest;

import com.gymbooking.auth.model.User;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/wallet/my") @RequiredArgsConstructor
class WalletController {
    private final WalletService wallets;
    @GetMapping WalletService.Balance balance(@AuthenticationPrincipal User user) { return wallets.balance(user); }
    @PostMapping("/top-ups") WalletService.Receipt topUp(@AuthenticationPrincipal User user, @Valid @RequestBody WalletRequest request) {
        return wallets.topUp(user,request);
    }
    @PostMapping("/withdrawals") WalletService.Receipt withdraw(@AuthenticationPrincipal User user, @Valid @RequestBody WalletRequest request) {
        return wallets.withdraw(user,request);
    }
}

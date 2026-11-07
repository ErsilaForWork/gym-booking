package com.gymbooking.common;

import lombok.RequiredArgsConstructor;
import org.springframework.transaction.support.TransactionSynchronization;

@RequiredArgsConstructor
final class AfterCommitAction implements TransactionSynchronization {
    private final Runnable action;

    @Override
    public void afterCommit() {
        action.run();
    }
}

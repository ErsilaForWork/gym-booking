package com.gymbooking.common;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Audit {

    public static void changed(String event, long actorId, long resourceId) {
        afterCommit(() -> log.info("{} actorId={} resourceId={}", event, actorId, resourceId));
    }

    public static void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new AfterCommitAction(action));
    }
}

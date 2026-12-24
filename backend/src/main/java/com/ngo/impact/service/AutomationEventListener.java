package com.ngo.impact.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

/**
 * Executes Excel synchronization and email dispatch asynchronously after the originating database
 * transaction commits, ensuring a fresh {@code REQUIRES_NEW} transaction detached from OSIV.
 */
@Component
@RequiredArgsConstructor
public class AutomationEventListener {

    public record OrderSyncRequestedEvent(Long orderId) {}
    public record EmailDispatchRequestedEvent(List<Long> notificationIds) {}

    private final PurchaseExcelService purchaseExcelService;
    private final EmailNotificationService emailNotificationService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrderSyncRequested(OrderSyncRequestedEvent event) {
        purchaseExcelService.syncOrderExternal(event.orderId());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onEmailDispatchRequested(EmailDispatchRequestedEvent event) {
        for (Long id : event.notificationIds()) {
            emailNotificationService.dispatchOne(id);
        }
    }
}

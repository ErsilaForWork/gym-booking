package com.gymbooking.subscription;

import com.gymbooking.auth.model.*;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.exception.*;
import com.gymbooking.payment.model.WalletEntity;
import com.gymbooking.payment.repository.WalletRepository;
import com.gymbooking.payment.service.WalletService;
import com.gymbooking.subscription.dto.PurchaseSubscriptionRequest;
import com.gymbooking.subscription.model.*;
import com.gymbooking.subscription.repository.*;
import com.gymbooking.subscription.service.SubscriptionService;
import org.junit.jupiter.api.*;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SubscriptionPurchaseServiceTest {
    final SubscriptionPlanRepository plans = mock(SubscriptionPlanRepository.class);
    final StudentSubscriptionRepository subscriptions = mock(StudentSubscriptionRepository.class);
    final SubscriptionUsageRepository usages = mock(SubscriptionUsageRepository.class);
    final SubscriptionPaymentRepository payments = mock(SubscriptionPaymentRepository.class);
    final UserRepository users = mock(UserRepository.class);
    final WalletRepository wallets = mock(WalletRepository.class);
    final WalletService walletService = mock(WalletService.class,
            withSettings().mockMaker(org.mockito.MockMakers.SUBCLASS));
    final Clock clock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"),ZoneOffset.UTC);
    final SubscriptionService service = new SubscriptionService(plans,subscriptions,usages,payments,
            users,wallets,walletService,clock);
    final User student = new User(9L,"student@test","Student","One","student",UserRole.STUDENT,true,
            Instant.now(),Instant.now());

    @BeforeEach void setup() {
        when(users.findLockedById(anyLong())).thenAnswer(call -> Optional.of(
                UserEntity.builder().id(call.getArgument(0)).build()));
    }

    @Test void purchaseDebitsWalletAndCreatesImmutableSnapshot() {
        SubscriptionPlanEntity plan = SubscriptionPlanEntity.builder().id(5L).trainerId(8L)
                .name("Monthly").description("12").price(new BigDecimal("20000.00"))
                .sessionCount(12).validityDays(30).active(true)
                .createdAt(clock.instant()).updatedAt(clock.instant()).build();
        when(plans.findLockedById(5L)).thenReturn(Optional.of(plan));
        WalletEntity wallet = WalletEntity.builder().userId(9L).balance(new BigDecimal("50000.00")).build();
        when(wallets.findById(9L)).thenReturn(Optional.of(wallet));
        doAnswer(call -> { wallet.debit(call.getArgument(1)); return null; })
                .when(walletService).debitLocked(eq(9L),any(BigDecimal.class));
        when(subscriptions.findByStudentIdAndRequestId(9L, UUID.fromString("c87e89ed-ed1e-45d4-920f-98c661f4717c")))
                .thenReturn(Optional.empty());
        when(subscriptions.save(any())).thenAnswer(call -> {
            StudentSubscriptionEntity subscription = call.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(subscription,"id",42L);
            return subscription;
        });

        var purchase = service.purchase(student,new PurchaseSubscriptionRequest(5L,
                UUID.fromString("c87e89ed-ed1e-45d4-920f-98c661f4717c")));

        assertEquals(42L,purchase.id());
        assertEquals(new BigDecimal("30000.00"),wallet.getBalance());
        assertEquals(Instant.parse("2026-12-31T10:00:00Z"),purchase.expiresAt());
        verify(walletService).debitLocked(9L,new BigDecimal("20000.00"));
        var savedSubscription = org.mockito.ArgumentCaptor.forClass(StudentSubscriptionEntity.class);
        verify(subscriptions).save(savedSubscription.capture());
        var savedPayment = org.mockito.ArgumentCaptor.forClass(SubscriptionPaymentEntity.class);
        verify(payments).save(savedPayment.capture());
        assertEquals(SubscriptionPaymentType.PURCHASE,savedPayment.getValue().getPaymentType());
        assertEquals(SubscriptionPaymentStatus.PURCHASED,savedPayment.getValue().getStatus());
        plan.update("Changed",null,new BigDecimal("30000.00"),20,60,clock.instant());
        when(subscriptions.findByIdAndStudentId(42L,9L)).thenReturn(Optional.of(savedSubscription.getValue()));
        assertEquals("Monthly",service.detail(student,42L).name());
        assertEquals(new BigDecimal("20000.00"),service.detail(student,42L).price());
    }

    @Test void inactiveAndInsufficientFundsAreRejected() {
        SubscriptionPlanEntity plan = SubscriptionPlanEntity.builder().id(5L).trainerId(8L)
                .name("Monthly").price(new BigDecimal("20000.00")).sessionCount(12).validityDays(30)
                .active(false).createdAt(clock.instant()).updatedAt(clock.instant()).build();
        when(plans.findLockedById(5L)).thenReturn(Optional.of(plan));
        assertEquals("SUBSCRIPTION_PLAN_NOT_ACTIVE",assertThrows(ConflictException.class,
                () -> service.purchase(student,new PurchaseSubscriptionRequest(5L,UUID.randomUUID()))).getCode());

        plan.deactivate(clock.instant());
        WalletEntity wallet = WalletEntity.builder().userId(9L).balance(new BigDecimal("100.00")).build();
        plan.activateForTest();
        assertThrows(ConflictException.class,() -> {
            when(wallets.findById(9L)).thenReturn(Optional.of(wallet));
            service.purchase(student,new PurchaseSubscriptionRequest(5L,UUID.randomUUID()));
        });
    }

    @Test void repeatedIdenticalRequestReturnsOriginalAndConflictReuseIsRejected() {
        SubscriptionPlanEntity plan = SubscriptionPlanEntity.builder().id(5L).trainerId(8L)
                .name("Monthly").price(new BigDecimal("20000.00")).sessionCount(12).validityDays(30)
                .active(true).createdAt(clock.instant()).updatedAt(clock.instant()).build();
        when(plans.findLockedById(5L)).thenReturn(Optional.of(plan));
        UUID requestId = UUID.randomUUID();
        StudentSubscriptionEntity original = StudentSubscriptionEntity.builder().id(42L).planId(5L)
                .studentId(9L).trainerId(8L).planName("Monthly").purchasedPrice(new BigDecimal("20000.00"))
                .totalSessions(12).remainingSessions(12).requestId(requestId).purchasedAt(clock.instant())
                .activatedAt(clock.instant()).expiresAt(clock.instant().plus(Duration.ofDays(30))).build();
        when(subscriptions.findByStudentIdAndRequestId(9L,requestId)).thenReturn(Optional.of(original));
        assertEquals(42L,service.purchase(student,new PurchaseSubscriptionRequest(5L,requestId)).id());
        verifyNoInteractions(walletService);

        assertThrows(ConflictException.class,() -> service.purchase(student,
                new PurchaseSubscriptionRequest(6L,requestId)));
    }
}

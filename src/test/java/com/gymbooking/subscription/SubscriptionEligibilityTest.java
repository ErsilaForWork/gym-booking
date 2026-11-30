package com.gymbooking.subscription;

import com.gymbooking.auth.model.*;
import com.gymbooking.auth.exception.EmailNotVerifiedException;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.exception.*;
import com.gymbooking.payment.repository.WalletRepository;
import com.gymbooking.payment.service.WalletService;
import com.gymbooking.subscription.model.*;
import com.gymbooking.subscription.repository.*;
import com.gymbooking.subscription.service.SubscriptionService;
import com.gymbooking.training.model.TrainingEntity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SubscriptionEligibilityTest {
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private final SubscriptionPlanRepository plans = mock(SubscriptionPlanRepository.class);
    private final StudentSubscriptionRepository subscriptions = mock(StudentSubscriptionRepository.class);
    private final SubscriptionUsageRepository usages = mock(SubscriptionUsageRepository.class);
    private final SubscriptionPaymentRepository payments = mock(SubscriptionPaymentRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final WalletRepository wallets = mock(WalletRepository.class);
    private final WalletService walletService = mock(WalletService.class,
            withSettings().mockMaker(org.mockito.MockMakers.SUBCLASS));
    private final SubscriptionService service = new SubscriptionService(plans,subscriptions,usages,payments,
            users,wallets,walletService,Clock.fixed(NOW,ZoneOffset.UTC));
    private final User student = user(9,UserRole.STUDENT,true);
    private final TrainingEntity training = training(8,NOW.plusSeconds(3600));

    @Test void expiredAndAtExpirySubscriptionsCannotBeUsed() {
        assertCode(NOW,training(8,NOW.plusSeconds(3600)),"SUBSCRIPTION_EXPIRED");
        assertCode(NOW.plusSeconds(7200), training(8,NOW.plusSeconds(7200)),
                "SUBSCRIPTION_NOT_ELIGIBLE");
        assertCode(NOW.plusSeconds(7200),training(8,NOW.plusSeconds(7201)),
                "SUBSCRIPTION_NOT_ELIGIBLE");
    }

    @Test void exhaustedSubscriptionCannotBeUsed() {
        assertCode(NOW.plusSeconds(86400),training,"SUBSCRIPTION_EXHAUSTED",0);
    }

    @Test void quoteWithoutSubscriptionDoesNotAccessRepositories() {
        assertNull(service.validateQuote(student, training, null));
        verifyNoInteractions(subscriptions, usages, users, payments, walletService);
    }

    @Test void reservationWithoutSubscriptionDoesNotAllocateASession() {
        assertNull(service.reserve(student, training, null, 101L, NOW));
        verifyNoInteractions(subscriptions, usages, users, payments, walletService);
    }

    @Test void eligibleQuoteLeavesSessionsAndPaymentsUntouched() {
        var subscription = subscription(8, 9, NOW.plusSeconds(7200), 2);
        when(subscriptions.findByIdAndStudentId(44L, 9L)).thenReturn(Optional.of(subscription));

        var quote = service.validateQuote(student, training, 44L);

        assertEquals(44L, quote.id());
        assertEquals(SubscriptionStatus.ACTIVE, quote.status());
        assertEquals(2, quote.remainingSessions());
        assertEquals(2, subscription.getRemainingSessions());
        verifyNoInteractions(usages, users, payments, walletService);
    }

    @Test void trainingStartingJustBeforeExpiryIsEligible() {
        Instant expiresAt = NOW.plusSeconds(7200);
        var subscription = subscription(8, 9, expiresAt, 1);
        when(subscriptions.findByIdAndStudentId(44L, 9L)).thenReturn(Optional.of(subscription));

        var quote = service.validateQuote(student, training(8, expiresAt.minusNanos(1000)), 44L);

        assertEquals(expiresAt, quote.expiresAt());
        assertEquals(SubscriptionStatus.ACTIVE, quote.status());
    }

    @Test void verifiedTrainerCannotGetStudentSubscriptionQuote() {
        User trainer = user(8, UserRole.TRAINER, true);

        var error = assertThrows(ForbiddenException.class, () -> service.validateQuote(trainer, training, 44L));

        assertEquals("ACCESS_DENIED", error.getCode());
        verifyNoInteractions(subscriptions, usages, users, payments);
    }

    @Test void detailOnlyLooksUpSubscriptionsOwnedByCurrentStudent() {
        when(subscriptions.findByIdAndStudentId(44L, 9L)).thenReturn(Optional.empty());

        var error = assertThrows(EntityNotFoundException.class, () -> service.detail(student, 44L));

        assertEquals("NOT_FOUND", error.getCode());
        verify(subscriptions).findByIdAndStudentId(44L, 9L);
        verifyNoMoreInteractions(subscriptions);
    }

    @Test void releasingBookingWithoutSubscriptionUsageDoesNothing() {
        when(usages.findReferenceByBookingId(101L)).thenReturn(Optional.empty());

        service.releaseBooking(101L);

        verify(usages).findReferenceByBookingId(101L);
        verifyNoMoreInteractions(usages);
        verifyNoInteractions(subscriptions, users, payments, walletService);
    }

    @Test void affectedTrainingUsersAreDeduplicatedAcrossReservedUsages() {
        when(usages.findReferencesByTrainingIdAndStatus(10L, SubscriptionUsageStatus.RESERVED))
                .thenReturn(List.of(new UsageReference(101, 9, 8), new UsageReference(102, 12, 8)));

        List<Long> userIds = service.affectedTrainingUserIds(10L);

        assertEquals(3, userIds.size());
        assertEquals(Set.of(8L, 9L, 12L), new HashSet<>(userIds));
    }

    @Test void subscriptionForAnotherTrainerCannotBeUsed() {
        assertCode(NOW.plusSeconds(86400),training(7,NOW.plusSeconds(3600)),
                "SUBSCRIPTION_TRAINER_MISMATCH");
    }

    @Test void anotherStudentCannotUseSubscriptionAndUnverifiedRolesAreRejected() {
        StudentSubscriptionEntity foreign = subscription(4,8,NOW.plusSeconds(86400),1);
        when(subscriptions.findLockedById(44L)).thenReturn(Optional.of(foreign));
        when(users.findLockedById(anyLong())).thenAnswer(call -> Optional.of(
                UserEntity.builder().id(call.getArgument(0)).build()));
        assertEquals("ACCESS_DENIED",assertThrows(ForbiddenException.class,
                () -> service.reserve(student,training,44L,101,NOW)).getCode());
        User unverified = user(9,UserRole.STUDENT,false);
        assertThrows(EmailNotVerifiedException.class,
                () -> service.validateQuote(unverified,training,44L));
        verify(usages,never()).save(any());
    }

    @Test void slotReservationDecrementsOnlyTheRemainingSessionAndProtectsLastSession() {
        StudentSubscriptionEntity lastSession = subscription(8,9,NOW.plusSeconds(86400),1);
        when(users.findLockedById(anyLong())).thenAnswer(call -> Optional.of(
                UserEntity.builder().id(call.getArgument(0)).build()));
        when(subscriptions.findLockedById(44L)).thenReturn(Optional.of(lastSession));
        when(usages.findAllocatedSlots(44L)).thenReturn(List.of());
        when(usages.save(any())).thenAnswer(call -> {
            SubscriptionUsageEntity usage = call.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(usage,"id",101L);
            return usage;
        });
        service.reserve(student,training,44L,101,NOW);
        assertEquals(0,lastSession.getRemainingSessions());
        var order=inOrder(users,subscriptions,usages);
        order.verify(users).findLockedById(8L);
        order.verify(users).findLockedById(9L);
        order.verify(subscriptions).findLockedById(44L);
        order.verify(usages).findAllocatedSlots(44L);
        order.verify(usages).save(any());
        clearInvocations(users,subscriptions,usages);
        assertEquals("SUBSCRIPTION_EXHAUSTED",assertThrows(ConflictException.class,
                () -> service.reserve(student,training,44L,102,NOW)).getCode());
        var lastOrder=inOrder(users,subscriptions,usages);
        lastOrder.verify(users).findLockedById(8L);
        lastOrder.verify(users).findLockedById(9L);
        lastOrder.verify(subscriptions).findLockedById(44L);
        verify(usages,never()).save(any());
    }

    @Test void repeatedCancellationRestoresOnceAndExpiredSubscriptionStaysExpired() {
        StudentSubscriptionEntity expiring = subscription(8,9,NOW.plusSeconds(60),1);
        when(users.findLockedById(anyLong())).thenAnswer(call -> Optional.of(
                UserEntity.builder().id(call.getArgument(0)).build()));
        when(subscriptions.findLockedById(44L)).thenReturn(Optional.of(expiring));
        when(usages.findAllocatedSlots(44L)).thenReturn(List.of());
        List<SubscriptionUsageEntity> rows = new ArrayList<>();
        when(usages.findReferenceByBookingId(101L)).thenAnswer(call -> rows.stream().findFirst()
                .map(row -> new UsageReference(row.getId(),row.getStudentId(),row.getTrainerId())));
        when(usages.findLockedById(101L)).thenAnswer(call -> rows.stream().findFirst());
        doAnswer(call -> {
            SubscriptionUsageEntity usage = call.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(usage,"id",101L);
            rows.add(usage);
            return rows.get(rows.size()-1);
        }).when(usages).save(any());
        service.reserve(student,training(8,NOW.plusSeconds(30)),44L,101,NOW);
        SubscriptionService afterExpiration = new SubscriptionService(plans,subscriptions,usages,payments,
                users,wallets,walletService,Clock.fixed(NOW.plusSeconds(120),ZoneOffset.UTC));
        afterExpiration.releaseBooking(101);
        afterExpiration.releaseBooking(101);
        assertEquals(1,expiring.getRemainingSessions());
        when(subscriptions.findByIdAndStudentId(44L,9L)).thenReturn(Optional.of(expiring));
        assertEquals(SubscriptionStatus.EXPIRED,afterExpiration.detail(student,44L).status());
    }

    @Test void settlementCreditsReservedAllocationOnce() {
        StudentSubscriptionEntity reserved = subscription(8,9,NOW.plusSeconds(86400),1);
        when(users.findLockedById(anyLong())).thenAnswer(call -> Optional.of(
                UserEntity.builder().id(call.getArgument(0)).build()));
        when(subscriptions.findLockedById(44L)).thenReturn(Optional.of(reserved));
        when(usages.findAllocatedSlots(44L)).thenReturn(List.of());
        AtomicLong nextId = new AtomicLong();
        List<SubscriptionUsageEntity> rows = new ArrayList<>();
        when(usages.save(any())).thenAnswer(call -> {
            SubscriptionUsageEntity usage = call.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(usage,"id",nextId.incrementAndGet());
            rows.add(usage);
            return usage;
        });
        when(usages.findReferencesByTrainingIdAndStatus(10L,SubscriptionUsageStatus.RESERVED)).thenAnswer(call ->
                rows.stream().filter(row -> row.getStatus() == SubscriptionUsageStatus.RESERVED)
                        .map(row -> new UsageReference(row.getId(),row.getStudentId(),row.getTrainerId())).toList());
        when(usages.findLockedByTrainingIdAndStatus(10L,SubscriptionUsageStatus.RESERVED)).thenAnswer(call ->
                rows.stream().filter(row -> row.getStatus() == SubscriptionUsageStatus.RESERVED).toList());
        when(payments.findLockedByUsageIdAndStatus(anyLong(),any())).thenReturn(List.of());

        service.reserve(student,training,44L,101,NOW);
        BigDecimal reservedAmount=rows.getFirst().getReservedAmount();
        service.settleTraining(10L,8L);
        service.settleTraining(10L,8L);

        verify(walletService,times(1)).creditLocked(8L,reservedAmount);
        assertEquals(SubscriptionUsageStatus.SETTLED,rows.getFirst().getStatus());
    }

    private void assertCode(Instant expiresAt,TrainingEntity training,String code) {
        assertCode(expiresAt,training,code,2);
    }

    private void assertCode(Instant expiresAt,TrainingEntity training,String code,int remaining) {
        when(subscriptions.findByIdAndStudentId(44L,9L)).thenReturn(Optional.of(subscription(8,9,expiresAt,remaining)));
        assertEquals(code,assertThrows(ConflictException.class,
                () -> service.validateQuote(student,training,44L)).getCode());
    }

    private StudentSubscriptionEntity subscription(long trainerId,long studentId,Instant expiresAt,int remaining) {
        return StudentSubscriptionEntity.builder().id(44L).planId(5L).studentId(studentId).trainerId(trainerId)
                .planName("Pass").purchasedPrice(new BigDecimal("1000.00")).totalSessions(3)
                .remainingSessions(remaining).requestId(UUID.randomUUID()).purchasedAt(NOW)
                .activatedAt(NOW).expiresAt(expiresAt).build();
    }

    private TrainingEntity training(long trainerId,Instant startsAt) {
        return TrainingEntity.builder().id(10L).trainerId(trainerId).startTime(startsAt).build();
    }

    private User user(long id,UserRole role,boolean verified) {
        return new User(id,"user@test","U","S","u",role,verified,NOW,NOW);
    }

    private record UsageReference(long id,long studentId,long trainerId)
            implements com.gymbooking.subscription.repository.SubscriptionUsageReference {
        public long getId() { return id; }
        public long getStudentId() { return studentId; }
        public long getTrainerId() { return trainerId; }
    }
}

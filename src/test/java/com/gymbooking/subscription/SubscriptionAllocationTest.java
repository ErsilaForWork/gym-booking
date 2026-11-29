package com.gymbooking.subscription;

import com.gymbooking.auth.model.*;
import com.gymbooking.auth.repository.UserRepository;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SubscriptionAllocationTest {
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
    private final User student = new User(1L,"s@test","S","T","s",UserRole.STUDENT,true,NOW,NOW);

    @Test void allocationsConserveOneThousandAcrossOutOfOrderCancelAndRebooking() {
        runArbitrarySequence("1000.00",3);
    }

    @Test void allocationsConserveOneHundredAcrossOutOfOrderCancelAndRebooking() {
        runArbitrarySequence("100.00",6);
    }

    private void runArbitrarySequence(String price, int sessions) {
        StudentSubscriptionEntity subscription = StudentSubscriptionEntity.builder().id(99L).planId(5L)
                .studentId(1L).trainerId(8L).planName("Pass").purchasedPrice(new BigDecimal(price))
                .totalSessions(sessions).remainingSessions(sessions).requestId(UUID.randomUUID())
                .purchasedAt(NOW).activatedAt(NOW).expiresAt(NOW.plusSeconds(86400)).build();
        when(users.findLockedById(anyLong())).thenAnswer(call -> Optional.of(
                UserEntity.builder().id(call.getArgument(0)).build()));
        when(subscriptions.findLockedById(99L)).thenReturn(Optional.of(subscription));
        List<SubscriptionUsageEntity> rows = new ArrayList<>();
        when(usages.save(any())).thenAnswer(call -> {
            SubscriptionUsageEntity row = call.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(row,"id",(long) rows.size() + 1);
            rows.add(row);
            return row;
        });
        when(usages.findReferenceByBookingId(anyLong())).thenAnswer(call ->
                rows.stream().filter(row -> row.getBookingId() == (long) call.getArgument(0))
                        .findFirst().map(row -> new UsageReference(row.getId(),row.getStudentId(),row.getTrainerId())));
        when(usages.findLockedById(anyLong())).thenAnswer(call ->
                rows.stream().filter(row -> row.getId() == (long) call.getArgument(0)).findFirst());
        when(usages.findReferencesByTrainingIdAndStatus(anyLong(),any())).thenAnswer(call ->
                rows.stream().filter(row -> row.getTrainingId() == (long) call.getArgument(0)
                        && row.getStatus() == call.getArgument(1))
                        .map(row -> new UsageReference(row.getId(),row.getStudentId(),row.getTrainerId())).toList());
        when(usages.findLockedByTrainingIdAndStatus(anyLong(),any())).thenAnswer(call ->
                rows.stream().filter(row -> row.getTrainingId() == (long) call.getArgument(0)
                        && row.getStatus() == call.getArgument(1)).toList());
        when(usages.findAllocatedSlots(anyLong())).thenAnswer(call -> rows.stream()
                .filter(row -> row.getSubscriptionId() == (long) call.getArgument(0)
                        && row.getStatus() != SubscriptionUsageStatus.RELEASED)
                .map(SubscriptionUsageEntity::getAllocationSlot).toList());
        when(payments.findByUsageIdAndStatus(anyLong(),any())).thenReturn(List.of());
        List<Long> initialBookings = new ArrayList<>();
        for (int i = 0; i < sessions; i++) {
            long bookingId = 101L + i;
            initialBookings.add(bookingId);
            reserve(training(bookingId),subscription,bookingId);
        }
        int settledIndex = sessions == 3 ? 1 : 2;
        long settledTraining = initialBookings.get(settledIndex);
        service.settleTraining(settledTraining,8);
        for (int i = 0; i < sessions; i++) {
            if (i != settledIndex) service.releaseBooking(initialBookings.get(i));
        }
        for (int i = 0; i < sessions - 1; i++) {
            long bookingId = 201L + i;
            reserve(training(bookingId),subscription,bookingId);
            service.settleTraining(bookingId,8);
        }

        BigDecimal settled = rows.stream().filter(row -> row.getStatus() == SubscriptionUsageStatus.SETTLED)
                .map(SubscriptionUsageEntity::getReservedAmount).reduce(BigDecimal.ZERO,BigDecimal::add);
        assertEquals(new BigDecimal(price),settled);
        assertTrue(settled.compareTo(subscription.getPurchasedPrice()) <= 0);
    }

    private void reserve(TrainingEntity training, StudentSubscriptionEntity subscription, long bookingId) {
        when(subscriptions.findLockedById(subscription.getId())).thenReturn(Optional.of(subscription));
        service.reserve(student,training,subscription.getId(),bookingId,NOW);
    }

    private TrainingEntity training(long trainingId) {
        return TrainingEntity.builder().id(trainingId).trainerId(8)
                .startTime(NOW.plusSeconds(3600)).build();
    }

    private record UsageReference(long id,long studentId,long trainerId)
            implements com.gymbooking.subscription.repository.SubscriptionUsageReference {
        public long getId() { return id; }
        public long getStudentId() { return studentId; }
        public long getTrainerId() { return trainerId; }
    }
}

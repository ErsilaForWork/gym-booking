package com.gymbooking.subscription.service;

import com.gymbooking.auth.exception.EmailNotVerifiedException;
import com.gymbooking.auth.model.User;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.common.exception.*;
import com.gymbooking.payment.model.WalletEntity;
import com.gymbooking.payment.repository.WalletRepository;
import com.gymbooking.payment.service.Money;
import com.gymbooking.payment.service.WalletService;
import com.gymbooking.subscription.dto.PurchaseSubscriptionRequest;
import com.gymbooking.subscription.dto.PurchasedSubscriptionResponse;
import com.gymbooking.subscription.model.*;
import com.gymbooking.subscription.repository.*;
import com.gymbooking.training.model.TrainingEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SubscriptionService {
    private final SubscriptionPlanRepository plans;
    private final StudentSubscriptionRepository subscriptions;
    private final SubscriptionUsageRepository usages;
    private final SubscriptionPaymentRepository payments;
    private final UserRepository users;
    private final WalletRepository wallets;
    private final WalletService walletService;
    private final Clock clock;

    @Transactional
    public PurchasedSubscriptionResponse purchase(User student, PurchaseSubscriptionRequest request) {
        requireStudent(student);
        if (request == null || request.planId() == null || request.requestId() == null) {
            throw new RequestValidationException(request == null ? "subscription purchase" : "requestId",
                    request == null ? "is required" : "must be a UUID");
        }
        users.findLockedById(student.getId()).orElseThrow(() -> new EntityNotFoundException("User",student.getId()));
        var previous = subscriptions.findByStudentIdAndRequestId(student.getId(),request.requestId());
        if (previous.isPresent()) {
            if (previous.get().getPlanId() != request.planId()) {
                throw new ConflictException("IDEMPOTENCY_CONFLICT","This requestId was used for a different subscription plan.");
            }
            return toResponse(previous.get());
        }
        SubscriptionPlanEntity plan = plans.findLockedById(request.planId())
                .orElseThrow(() -> new EntityNotFoundException("SubscriptionPlan",request.planId()));
        if (!plan.isActive()) throw new ConflictException("SUBSCRIPTION_PLAN_NOT_ACTIVE","This subscription plan is inactive.");
        Instant now = now();
        WalletEntity wallet = wallets.findById(student.getId())
                .orElseThrow(() -> new ConflictException("INSUFFICIENT_FUNDS","The wallet has insufficient funds."));
        if (wallet.getBalance().compareTo(plan.getPrice()) < 0) {
            throw new ConflictException("INSUFFICIENT_FUNDS","The wallet has insufficient funds.");
        }
        walletService.debitLocked(student.getId(),plan.getPrice());
        Instant expiresAt = now.plus(Duration.ofDays(plan.getValidityDays()));
        StudentSubscriptionEntity subscription = subscriptions.save(StudentSubscriptionEntity.builder()
                .planId(plan.getId()).studentId(student.getId()).trainerId(plan.getTrainerId())
                .planName(plan.getName()).purchasedPrice(plan.getPrice()).totalSessions(plan.getSessionCount())
                .remainingSessions(plan.getSessionCount()).requestId(request.requestId())
                .purchasedAt(now).activatedAt(now).expiresAt(expiresAt).build());
        payments.save(SubscriptionPaymentEntity.builder().subscriptionId(subscription.getId())
                .studentId(student.getId()).trainerId(plan.getTrainerId()).usageId(null)
                .paymentType(SubscriptionPaymentType.PURCHASE).amount(plan.getPrice())
                .status(SubscriptionPaymentStatus.PURCHASED)
                .createdAt(now).resolvedAt(now).build());
        return toResponse(subscription);
    }

    @Transactional(readOnly = true)
    public PageResponse<PurchasedSubscriptionResponse> my(User student, PageRequest page) {
        requireStudent(student);
        return page.read(Sort.by(Sort.Direction.DESC,"purchasedAt","id"), pageable ->
                subscriptions.findByStudentId(student.getId(),pageable).map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public PurchasedSubscriptionResponse detail(User student, long subscriptionId) {
        requireStudent(student);
        StudentSubscriptionEntity subscription = subscriptions.findByIdAndStudentId(subscriptionId,student.getId())
                .orElseThrow(() -> new EntityNotFoundException("StudentSubscription",subscriptionId));
        return toResponse(subscription);
    }

    @Transactional(readOnly = true)
    public PurchasedSubscriptionResponse validateQuote(User student, TrainingEntity training, Long subscriptionId) {
        if (subscriptionId == null) return null;
        requireStudent(student);
        StudentSubscriptionEntity subscription = ownedSubscription(student,subscriptionId);
        validateEligibility(subscription,training,now());
        return toResponse(subscription);
    }

    @Transactional
    public BigDecimal reserve(User student, TrainingEntity training, Long subscriptionId, long bookingId, Instant createdAt) {
        if (subscriptionId == null) return null;
        requireStudent(student);
        lockUsers(List.of(student.getId(),training.getTrainerId()));
        StudentSubscriptionEntity subscription = ownedSubscriptionLocked(student,subscriptionId);
        validateEligibility(subscription,training,createdAt);
        int allocationSlot = nextAllocationSlot(subscription);
        BigDecimal allocated = allocation(subscription,allocationSlot);
        subscription.consume();
        SubscriptionUsageEntity usage = usages.save(SubscriptionUsageEntity.builder()
                .subscriptionId(subscription.getId()).bookingId(bookingId).bookingIdSnapshot(bookingId)
                .allocationSlot(allocationSlot).trainingId(training.getId())
                .studentId(student.getId()).trainerId(training.getTrainerId()).reservedAmount(allocated)
                .status(SubscriptionUsageStatus.RESERVED).createdAt(createdAt).updatedAt(createdAt).build());
        payments.save(SubscriptionPaymentEntity.builder().subscriptionId(subscription.getId())
                .studentId(student.getId()).trainerId(training.getTrainerId()).usageId(usage.getId())
                .paymentType(SubscriptionPaymentType.SESSION).amount(allocated)
                .status(SubscriptionPaymentStatus.RESERVED)
                .createdAt(createdAt).resolvedAt(null).build());
        return allocated;
    }

    @Transactional
    public void releaseBooking(long bookingId) {
        usages.findReferenceByBookingId(bookingId).ifPresent(reference -> {
            lockUsers(List.of(reference.getStudentId(),reference.getTrainerId()));
            SubscriptionUsageEntity usage = usages.findLockedById(reference.getId())
                    .orElseThrow(() -> new EntityNotFoundException("SubscriptionUsage",reference.getId()));
            if (usage.getStatus() != SubscriptionUsageStatus.RESERVED) return;
            StudentSubscriptionEntity subscription = subscriptions.findLockedById(usage.getSubscriptionId())
                    .orElseThrow(() -> new EntityNotFoundException("StudentSubscription",usage.getSubscriptionId()));
            usage.release(now());
            subscription.restore();
            payments.findLockedByUsageIdAndStatus(usage.getId(),SubscriptionPaymentStatus.RESERVED)
                    .forEach(payment -> payment.release(now()));
        });
    }

    @Transactional
    public void releaseTraining(long trainingId) {
        List<SubscriptionUsageReference> candidates = usages.findReferencesByTrainingIdAndStatus(
                trainingId,SubscriptionUsageStatus.RESERVED);
        lockUsers(candidates.stream().flatMap(usage -> java.util.stream.Stream.of(usage.getStudentId(),usage.getTrainerId()))
                .distinct().sorted().toList());
        List<SubscriptionUsageEntity> reserved = usages.findLockedByTrainingIdAndStatus(
                trainingId,SubscriptionUsageStatus.RESERVED);
        for (SubscriptionUsageEntity usage : reserved) {
            StudentSubscriptionEntity subscription = subscriptions.findLockedById(usage.getSubscriptionId())
                    .orElseThrow(() -> new EntityNotFoundException("StudentSubscription",usage.getSubscriptionId()));
            usage.release(now());
            subscription.restore();
            payments.findLockedByUsageIdAndStatus(usage.getId(),SubscriptionPaymentStatus.RESERVED)
                    .forEach(payment -> payment.release(now()));
        }
    }

    @Transactional
    public void settleTraining(long trainingId, long trainerId) {
        List<SubscriptionUsageReference> candidates = usages.findReferencesByTrainingIdAndStatus(
                trainingId,SubscriptionUsageStatus.RESERVED);
        if (candidates.isEmpty()) return;
        lockUsers(java.util.stream.Stream.concat(
                        java.util.stream.Stream.of(trainerId),
                        candidates.stream().map(SubscriptionUsageReference::getStudentId))
                .distinct().sorted().toList());
        List<SubscriptionUsageEntity> reserved = usages.findLockedByTrainingIdAndStatus(
                trainingId,SubscriptionUsageStatus.RESERVED);
        if (reserved.isEmpty()) return;
        BigDecimal total = reserved.stream().map(SubscriptionUsageEntity::getReservedAmount)
                .reduce(Money.ZERO,BigDecimal::add);
        if (total.signum() > 0) walletService.creditLocked(trainerId,total);
        Instant now = now();
        for (SubscriptionUsageEntity usage : reserved) {
            usage.settle(now);
            payments.findLockedByUsageIdAndStatus(usage.getId(),SubscriptionPaymentStatus.RESERVED)
                    .forEach(payment -> payment.settle(now));
        }
    }

    @Transactional(readOnly = true)
    public List<Long> affectedTrainingUserIds(long trainingId) {
        return usages.findReferencesByTrainingIdAndStatus(trainingId,SubscriptionUsageStatus.RESERVED).stream()
                .flatMap(usage -> java.util.stream.Stream.of(usage.getStudentId(),usage.getTrainerId()))
                .distinct().toList();
    }

    private StudentSubscriptionEntity ownedSubscription(User student,long id) {
        return subscriptions.findByIdAndStudentId(id,student.getId())
                .orElseThrow(() -> new EntityNotFoundException("StudentSubscription",id));
    }

    private StudentSubscriptionEntity ownedSubscriptionLocked(User student,long id) {
        StudentSubscriptionEntity subscription = subscriptions.findLockedById(id)
                .orElseThrow(() -> new EntityNotFoundException("StudentSubscription",id));
        if (subscription.getStudentId() != student.getId()) throw new ForbiddenException("ACCESS_DENIED","You cannot use another student's subscription.");
        return subscription;
    }

    private void validateEligibility(StudentSubscriptionEntity subscription, TrainingEntity training, Instant now) {
        if (subscription.getTrainerId() != training.getTrainerId()) {
            throw new ConflictException("SUBSCRIPTION_TRAINER_MISMATCH","The subscription belongs to another trainer.");
        }
        if (!now.isBefore(subscription.getExpiresAt())) {
            throw new ConflictException("SUBSCRIPTION_EXPIRED","The subscription is expired.");
        }
        if (subscription.getRemainingSessions() <= 0) {
            throw new ConflictException("SUBSCRIPTION_EXHAUSTED","The subscription has no remaining sessions.");
        }
        if (!training.getStartTime().isBefore(subscription.getExpiresAt())) {
            throw new ConflictException("SUBSCRIPTION_NOT_ELIGIBLE","Training must start before subscription expiration.");
        }
    }

    private int nextAllocationSlot(StudentSubscriptionEntity subscription) {
        Set<Integer> occupied = new HashSet<>(usages.findAllocatedSlots(subscription.getId()));
        for (int slot = 1; slot <= subscription.getTotalSessions(); slot++) {
            if (!occupied.contains(slot)) return slot;
        }
        throw new ConflictException("SUBSCRIPTION_EXHAUSTED","The subscription has no allocatable session.");
    }

    private BigDecimal allocation(StudentSubscriptionEntity subscription, int slot) {
        BigDecimal price = subscription.getPurchasedPrice();
        int total = subscription.getTotalSessions();
        BigDecimal previous = allocatedThrough(price,total,slot - 1);
        BigDecimal current = allocatedThrough(price,total,slot);
        return current.subtract(previous).setScale(2,RoundingMode.UNNECESSARY);
    }

    private BigDecimal allocatedThrough(BigDecimal price,int total,int sessions) {
        if (sessions == 0) return Money.ZERO;
        return price.multiply(BigDecimal.valueOf(sessions))
                .divide(BigDecimal.valueOf(total),2,RoundingMode.HALF_UP);
    }

    private void lockUsers(List<Long> ids) {
        ids.stream().distinct().sorted().forEach(id -> users.findLockedById(id)
                .orElseThrow(() -> new EntityNotFoundException("User",id)));
    }

    private PurchasedSubscriptionResponse toResponse(StudentSubscriptionEntity subscription) {
        Instant now = now();
        return new PurchasedSubscriptionResponse(subscription.getId(),subscription.getPlanId(),
                subscription.getTrainerId(),subscription.getPlanName(),subscription.getPurchasedPrice(),"KZT",
                subscription.getTotalSessions(),subscription.getRemainingSessions(),
                subscription.effectiveStatus(now),subscription.getPurchasedAt(),subscription.getExpiresAt());
    }

    private void requireStudent(User student) {
        if (!student.isVerified()) throw new EmailNotVerifiedException();
        if (student.getRole() != UserRole.STUDENT) throw new ForbiddenException("ACCESS_DENIED","Only students can manage subscriptions.");
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}

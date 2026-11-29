package com.gymbooking.rewards.service;

import com.gymbooking.auth.exception.EmailNotVerifiedException;
import com.gymbooking.auth.model.User;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.exception.ConflictException;
import com.gymbooking.common.exception.EntityNotFoundException;
import com.gymbooking.common.exception.ForbiddenException;
import com.gymbooking.common.exception.RequestValidationException;
import com.gymbooking.rewards.dto.PurchaseRequest;
import com.gymbooking.rewards.model.RewardBalanceEntity;
import com.gymbooking.rewards.model.RewardPurchaseEntity;
import com.gymbooking.rewards.model.RewardsSnapshot;
import com.gymbooking.rewards.repository.RewardBalanceRepository;
import com.gymbooking.rewards.repository.RewardPurchaseRepository;
import com.gymbooking.rewards.repository.TrainerRewardBalanceRepository;
import com.gymbooking.rewards.repository.TrainerDiscountRepository;
import com.gymbooking.rewards.model.TrainerRewardBalanceEntity;
import com.gymbooking.rewards.model.TrainerDiscountEntity;
import com.gymbooking.rewards.model.TrainerRewardsSnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RewardsService {
    private final UserRepository users;
    private final RewardBalanceRepository balances;
    private final RewardPurchaseRepository purchases;
    private final DiscountCatalog catalog;
    private final Clock clock;
    private final TrainerRewardBalanceRepository trainerBalances;
    private final TrainerDiscountRepository trainerDiscounts;

    @Transactional
    public TrainerRewardsSnapshot my(User student, long trainerId) {
        requireStudent(student);
        requireTrainer(trainerId);
        lockStudent(student.getId());
        return trainerSnapshot(student.getId(),trainerId);
    }

    @Transactional
    public TrainerRewardsSnapshot purchase(User student, long trainerId, PurchaseRequest request) {
        requireStudent(student);
        requireTrainer(trainerId);
        int price=catalog.price(request.percent());
        if (request.requestId()==null) throw new RequestValidationException("requestId","must be a UUID");
        long studentId=student.getId();
        lockStudent(studentId);
        var previous=trainerDiscounts.findByStudentIdAndRequestId(studentId,request.requestId());
        if (previous.isPresent()) {
            var discount=previous.get();
            if (discount.getTrainerId()!=trainerId || discount.getPercent()!=request.percent())
                throw new ConflictException("IDEMPOTENCY_CONFLICT","This requestId was used for another trainer or discount.");
            return trainerSnapshot(studentId,trainerId);
        }
        var balance=trainerBalances.findByStudentIdAndTrainerId(studentId,trainerId).orElse(null);
        if (balance==null || balance.getStars()<price) throw new ConflictException("INSUFFICIENT_STARS","You do not have enough stars from this trainer.");
        balance.spend(price);
        trainerDiscounts.save(TrainerDiscountEntity.builder().studentId(studentId).trainerId(trainerId)
                .percent(request.percent()).priceStars(price).requestId(request.requestId())
                .createdAt(clock.instant().truncatedTo(ChronoUnit.MICROS)).build());
        return trainerSnapshot(studentId,trainerId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void awardAttendance(long trainerId, List<Long> studentIds) {
        var ids=studentIds.stream().distinct().sorted().toList();
        ids.forEach(this::lockStudent);
        for (long studentId:ids) {
            var balance=trainerBalances.findByStudentIdAndTrainerId(studentId,trainerId).orElseGet(()->
                    trainerBalances.save(TrainerRewardBalanceEntity.builder().studentId(studentId).trainerId(trainerId).build()));
            balance.addAttendanceStar();
        }
    }

    @Transactional(readOnly = true)
    public int discountPercent(long studentId, long trainerId, long discountId) {
        return availableDiscount(studentId,trainerId,discountId).getPercent();
    }

    // Payment service owns the user lock and the transaction across wallet and rewards.
    @Transactional(propagation = Propagation.MANDATORY)
    public void consumeDiscount(long studentId, long trainerId, long discountId) {
        availableDiscount(studentId,trainerId,discountId).consume();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void restoreDiscount(long studentId, long discountId) {
        var discount=trainerDiscounts.findById(discountId).filter(d->d.getStudentId()==studentId)
                .orElseThrow(()->new ConflictException("DISCOUNT_UNAVAILABLE","The discount is unavailable."));
        discount.restore();
    }

    private TrainerDiscountEntity availableDiscount(long studentId, long trainerId, long discountId) {
        return trainerDiscounts.findById(discountId)
                .filter(d->d.getStudentId()==studentId && d.getTrainerId()==trainerId && !d.isConsumed())
                .orElseThrow(()->new ConflictException("DISCOUNT_UNAVAILABLE","The discount is unavailable or belongs to another student or trainer."));
    }

    private void requireTrainer(long id) {
        if (!users.existsByIdAndRoleAndVerifiedTrue(id,UserRole.TRAINER)) throw new EntityNotFoundException("Trainer",id);
    }

    private TrainerRewardsSnapshot trainerSnapshot(long studentId, long trainerId) {
        long stars=trainerBalances.findByStudentIdAndTrainerId(studentId,trainerId).map(TrainerRewardBalanceEntity::getStars).orElse(0L);
        var available=trainerDiscounts.findByStudentIdAndTrainerIdAndConsumedFalse(studentId,trainerId);
        return new TrainerRewardsSnapshot(trainerId,stars,catalog.offers().stream().map(offer->
                new RewardsSnapshot.Discount(offer.percent(),offer.priceStars(),available.stream().filter(d->d.getPercent()==offer.percent()).count())).toList(),
                available.stream().sorted(java.util.Comparator.comparing(TrainerDiscountEntity::getId))
                        .map(d->new TrainerRewardsSnapshot.AvailableDiscount(d.getId(),d.getPercent())).toList());
    }

    // Use a write transaction: the user's row lock is also the snapshot barrier for GET.
    @Transactional
    public RewardsSnapshot my(User student) {
        requireStudent(student);
        lockStudent(student.getId());
        return snapshot(student.getId());
    }

    @Transactional
    public RewardsSnapshot purchase(User student, PurchaseRequest request) {
        requireStudent(student);
        int price = catalog.price(request.percent());
        if (request.requestId() == null) throw new RequestValidationException("requestId", "must be a UUID");
        long studentId = student.getId();
        lockStudent(studentId);
        var previous = purchases.findByStudentIdAndRequestId(studentId, request.requestId());
        if (previous.isPresent()) {
            if (previous.get().getPercent() != request.percent()) {
                throw new ConflictException("IDEMPOTENCY_CONFLICT",
                        "This requestId has already been used for a different discount.");
            }
            return snapshot(studentId);
        }
        // A failed first purchase must not create a balance or a purchase record.
        var balance = balances.findById(studentId).orElse(null);
        if (balance == null || balance.getStars() < price) {
            throw new ConflictException("INSUFFICIENT_STARS", "You do not have enough stars for this discount.");
        }
        balance.spend(price);
        purchases.save(RewardPurchaseEntity.builder().studentId(studentId).percent(request.percent())
                .priceStars(price).requestId(request.requestId())
                .createdAt(clock.instant().truncatedTo(ChronoUnit.MICROS)).build());
        return snapshot(studentId);
    }

    // Completion owns the transaction, including all students, attendance and training status.
    @Transactional(propagation = Propagation.MANDATORY)
    public void awardAttendance(List<Long> studentIds) {
        var orderedIds = studentIds.stream().distinct().sorted().toList();
        // Lock existing users even before the first balance exists. Stable order avoids deadlocks.
        orderedIds.forEach(this::lockStudent);
        for (long studentId : orderedIds) {
            var balance = balances.findById(studentId).orElseGet(() ->
                    balances.save(RewardBalanceEntity.builder().studentId(studentId).build()));
            balance.addAttendanceStar();
        }
    }

    private void lockStudent(long id) {
        users.findLockedById(id).orElseThrow(() -> new EntityNotFoundException("User", id));
    }

    private RewardsSnapshot snapshot(long studentId) {
        long stars = balances.findById(studentId).map(RewardBalanceEntity::getStars).orElse(0L);
        var counts = new HashMap<Integer, Long>();
        purchases.countDiscounts(studentId).forEach(count -> counts.put(count.getPercent(), count.getAvailableCount()));
        return new RewardsSnapshot(stars, catalog.offers().stream().map(offer ->
                new RewardsSnapshot.Discount(offer.percent(), offer.priceStars(),
                        counts.getOrDefault(offer.percent(), 0L))).toList());
    }

    private static void requireStudent(User student) {
        if (!student.isVerified()) throw new EmailNotVerifiedException();
        if (student.getRole() != UserRole.STUDENT) {
            throw new ForbiddenException("ACCESS_DENIED", "Only students can access personal rewards.");
        }
    }
}

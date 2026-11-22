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

    // Use a write transaction: SELECT FOR UPDATE is also the snapshot barrier for GET.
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

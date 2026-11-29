package com.gymbooking.payment.service;

import com.gymbooking.payment.model.PaymentStatus;
import com.gymbooking.payment.model.BookingPaymentEntity;
import com.gymbooking.payment.model.BookingQuote;
import com.gymbooking.payment.repository.BookingPaymentRepository;

import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.exception.*;
import com.gymbooking.rewards.service.RewardsService;
import com.gymbooking.training.model.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class BookingPaymentService {
    private final UserRepository users;
    private final WalletService wallets;
    private final RewardsService rewards;
    private final BookingPaymentRepository payments;
    private final Clock clock;

    @Transactional(propagation = Propagation.MANDATORY)
    public void prepare(long studentId) {
        // Establish the common user serialization boundary before creating a booking.
        lockUsers(List.of(studentId));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void prepareUsers(List<Long> userIds) {
        lockUsers(userIds);
    }

    @Transactional(readOnly = true, propagation = Propagation.MANDATORY)
    public List<Long> affectedStudentIds(long trainingId) {
        return payments.findStudentIdsByTrainingIdAndStatus(trainingId,PaymentStatus.HELD).stream()
                .distinct().toList();
    }

    @Transactional(readOnly = true)
    public BookingQuote quote(long studentId, TrainingEntity training, Long discountId) {
        BigDecimal price = training.getPrice();
        if (price.signum() == 0) {
            return new BookingQuote(Money.ZERO, null, 0, Money.ZERO, "KZT");
        }
        int percent = 0;
        if (discountId != null) {
            if (!training.isRewardsEnabled()) {
                throw new ConflictException("REWARDS_DISABLED", "This training does not accept discounts.");
            }
            percent = rewards.discountPercent(studentId, training.getTrainerId(), discountId);
        }
        return new BookingQuote(price, discountId, percent, Money.total(price, percent), "KZT");
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void charge(BookingEntity booking, Long discountId) {
        long studentId = booking.getStudent().getId();
        lockUsers(List.of(studentId));
        var training = booking.getTraining();
        var quote = quote(studentId, training, discountId);
        if (quote.total().signum() > 0) {
            wallets.debitLocked(studentId, quote.total());
        }
        if (quote.discountPurchaseId() != null) {
            rewards.consumeDiscount(studentId, training.getTrainerId(), quote.discountPurchaseId());
        }
        booking.recordPayment(quote.originalPrice(), quote.discountPurchaseId(), quote.discountPercent(), quote.total());
        payments.save(BookingPaymentEntity.builder().bookingId(booking.getId()).trainingId(training.getId())
                .trainerId(training.getTrainerId()).studentId(studentId).originalPrice(quote.originalPrice())
                .discountPurchaseId(quote.discountPurchaseId()).discountPercent(quote.discountPercent()).paidAmount(quote.total())
                .status(PaymentStatus.HELD).createdAt(clock.instant().truncatedTo(ChronoUnit.MICROS)).build());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void refund(BookingEntity booking) {
        if (booking.getSubscriptionId() != null) return;
        var studentId = payments.findHeldStudentIdByBookingId(booking.getId());
        if (studentId.isEmpty()) return; // Legacy bookings were free; settled payments are final.
        lockUsers(List.of(studentId.get()));
        payments.findLockedHeldByBookingId(booking.getId()).ifPresent(this::refundLocked);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void refundTraining(long trainingId) {
        lockUsers(payments.findStudentIdsByTrainingIdAndStatus(trainingId,PaymentStatus.HELD));
        payments.findLockedByTrainingIdAndStatus(trainingId,PaymentStatus.HELD).forEach(this::refundLocked);
    }

    private void refundLocked(BookingPaymentEntity payment) {
        if (payment.getPaidAmount().signum() > 0) {
            wallets.creditLocked(payment.getStudentId(), payment.getPaidAmount());
        }
        if (payment.getDiscountPurchaseId() != null) {
            rewards.restoreDiscount(payment.getStudentId(), payment.getDiscountPurchaseId());
        }
        payment.resolve(PaymentStatus.REFUNDED, clock.instant().truncatedTo(ChronoUnit.MICROS));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void settle(TrainingEntity training, List<BookingEntity> confirmed) {
        // Training -> all users sorted -> wallets/rewards. Never acquire a training lock while holding a user lock.
        // Include the roster and any durable payment rows not tied to a booking.
        var candidates = payments.findStudentIdsByTrainingIdAndStatus(training.getId(),PaymentStatus.HELD);
        lockUsers(Stream.concat(Stream.concat(Stream.of(training.getTrainerId()),
                        confirmed.stream().map(booking -> booking.getStudent().getId())),
                candidates.stream()).toList());
        var held = payments.findLockedByTrainingIdAndStatus(training.getId(), PaymentStatus.HELD);
        BigDecimal total = held.stream().map(BookingPaymentEntity::getPaidAmount).reduce(Money.ZERO, BigDecimal::add);
        if (total.signum() > 0) {
            wallets.creditLocked(training.getTrainerId(), total);
        }
        held.forEach(payment -> payment.resolve(PaymentStatus.SETTLED, clock.instant().truncatedTo(ChronoUnit.MICROS)));
    }

    private void lockUsers(List<Long> ids) {
        ids.stream().distinct().sorted().forEach(id -> users.findLockedById(id)
                .orElseThrow(() -> new EntityNotFoundException("User", id)));
    }
}

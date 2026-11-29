package com.gymbooking.payment;

import com.gymbooking.payment.service.WalletService;
import com.gymbooking.payment.service.BookingPaymentService;
import com.gymbooking.payment.model.PaymentStatus;
import com.gymbooking.payment.model.BookingPaymentEntity;
import com.gymbooking.payment.repository.BookingPaymentRepository;

import com.gymbooking.auth.model.*;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.rewards.service.RewardsService;
import com.gymbooking.common.exception.*;
import com.gymbooking.training.model.*;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class BookingPaymentServiceTest {
    final UserRepository users = mock(UserRepository.class);
    final WalletService wallets = mock(WalletService.class, withSettings().mockMaker(org.mockito.MockMakers.SUBCLASS));
    final RewardsService rewards = mock(RewardsService.class, withSettings().mockMaker(org.mockito.MockMakers.SUBCLASS));
    final BookingPaymentRepository payments = mock(BookingPaymentRepository.class);
    final BookingPaymentService service = new BookingPaymentService(users,wallets,rewards,payments,Clock.systemUTC());
    TrainingEntity training = TrainingEntity.builder().id(42L).trainerId(8).price(new BigDecimal("4000.00")).rewardsEnabled(true).build();
    BookingEntity booking = BookingEntity.builder().id(17L).training(training).student(UserEntity.builder().id(9L).build()).status(BookingStatus.CONFIRMED).build();
    BookingPaymentEntity payment;
    @BeforeEach void setup() {
        when(users.findLockedById(anyLong())).thenAnswer(c -> Optional.of(UserEntity.builder().id(c.getArgument(0)).build()));
        when(rewards.discountPercent(9,8,5)).thenReturn(25);
        when(payments.save(any())).thenAnswer(c -> {payment=c.getArgument(0);return payment;});
        when(payments.findByBookingId(17L)).thenAnswer(c -> Optional.ofNullable(payment));
        when(payments.findHeldStudentIdByBookingId(17L)).thenAnswer(c ->
                payment != null && payment.getStatus() == PaymentStatus.HELD
                        ? Optional.of(payment.getStudentId()) : Optional.empty());
        when(payments.findLockedHeldByBookingId(17L)).thenAnswer(c ->
                payment != null && payment.getStatus() == PaymentStatus.HELD ? Optional.of(payment) : Optional.empty());
        when(payments.findByTrainingIdAndStatus(42,PaymentStatus.HELD)).thenAnswer(c -> payment != null && payment.getStatus()==PaymentStatus.HELD ? List.of(payment):List.of());
        when(payments.findStudentIdsByTrainingIdAndStatus(42,PaymentStatus.HELD)).thenAnswer(c ->
                payment != null && payment.getStatus()==PaymentStatus.HELD ? List.of(payment.getStudentId()):List.of());
        when(payments.findLockedByTrainingIdAndStatus(42,PaymentStatus.HELD)).thenAnswer(c ->
                payment != null && payment.getStatus()==PaymentStatus.HELD ? List.of(payment):List.of());
    }
    @Test void quoteDoesNotSpendAndPaymentUsesSameRounding() {
        var quote = service.quote(9,training,5L);
        assertEquals(new BigDecimal("4000.00"),quote.originalPrice());
        assertEquals(new BigDecimal("3000.00"),quote.total());
        verifyNoInteractions(wallets);
        verify(rewards,never()).consumeDiscount(anyLong(),anyLong(),anyLong());
        service.charge(booking,5L);
        assertEquals(quote.total(),booking.getPaidAmount());
        assertEquals(25,booking.getDiscountPercent());
        verify(wallets).debitLocked(9,new BigDecimal("3000.00"));
        verify(rewards).consumeDiscount(9,8,5);
        var order = inOrder(users,rewards,wallets);
        order.verify(users).findLockedById(9L);
        order.verify(rewards).discountPercent(9,8,5);
        order.verify(wallets).debitLocked(9,new BigDecimal("3000.00"));
    }
    @Test void cancelRefundsActualAmountAndDiscountOnlyOnce() {
        service.charge(booking,5L);
        service.refund(booking);service.refund(booking);
        verify(wallets,times(1)).creditLocked(9,new BigDecimal("3000.00"));
        verify(rewards,times(1)).restoreDiscount(9,5);
        assertEquals(PaymentStatus.REFUNDED,payment.getStatus());
    }
    @Test void fullDiscountNeedsNoWalletAndIsRestored() {
        when(rewards.discountPercent(9,8,5)).thenReturn(100);
        service.charge(booking,5L);service.refund(booking);
        verifyNoInteractions(wallets);
        verify(rewards).restoreDiscount(9,5);
    }
    @Test void freeTrainingIgnoresDiscountWithoutWalletOrRewardConsumption() {
        training=TrainingEntity.builder().id(42L).trainerId(8).price(BigDecimal.ZERO).rewardsEnabled(false).build();
        booking=BookingEntity.builder().id(17L).training(training).student(UserEntity.builder().id(9L).build()).build();
        service.charge(booking,5L);
        assertNull(booking.getDiscountPurchaseId());assertEquals(0,booking.getDiscountPercent());
        verifyNoInteractions(wallets,rewards);
    }
    @Test void disabledProgramAndUnavailableDiscountAreRejectedBeforeSpending() {
        training=TrainingEntity.builder().id(42L).trainerId(8).price(BigDecimal.ONE).rewardsEnabled(false).build();
        assertEquals("REWARDS_DISABLED",assertThrows(ConflictException.class,()->service.quote(9,training,5L)).getCode());
        when(rewards.discountPercent(9,8,5)).thenThrow(new ConflictException("DISCOUNT_UNAVAILABLE","Unavailable"));
        assertThrows(ConflictException.class,()->service.charge(booking,5L));
        verifyNoInteractions(wallets);verify(payments,never()).save(any());
    }
    @Test void insufficientFundsDoesNotConsumeDiscountOrWritePayment() {
        doThrow(new ConflictException("INSUFFICIENT_FUNDS","Insufficient")).when(wallets).debitLocked(9,new BigDecimal("3000.00"));
        assertThrows(ConflictException.class,()->service.charge(booking,5L));
        verify(rewards,never()).consumeDiscount(anyLong(),anyLong(),anyLong());
        verify(payments,never()).save(any());
    }
    @Test void settlementIncludesAbsencesIsIdempotentAndSurvivesDeletion() {
        service.charge(booking,5L);
        service.settle(training,List.of(booking));service.settle(training,List.of(booking));service.refundTraining(42);
        verify(wallets,times(1)).creditLocked(8,new BigDecimal("3000.00"));
        verify(rewards,never()).restoreDiscount(anyLong(),anyLong());
        assertEquals(PaymentStatus.SETTLED,payment.getStatus());
    }
    @Test void bulkRefundAndLegacyUnpaidBooking() {
        service.refund(booking);verifyNoInteractions(wallets,rewards);
        service.charge(booking,5L);service.refundTraining(42);service.refundTraining(42);
        verify(wallets,times(1)).creditLocked(9,new BigDecimal("3000.00"));
    }
    @Test void roundingHalfUpIsShared() {
        training=TrainingEntity.builder().price(new BigDecimal("0.01")).trainerId(8).rewardsEnabled(true).build();
        when(rewards.discountPercent(9,8,5)).thenReturn(50);
        assertEquals(new BigDecimal("0.01"),service.quote(9,training,5L).total());
    }

    @Test void prepareUsersLocksDistinctIdsInAscendingOrder() {
        service.prepareUsers(List.of(19L,4L,19L,8L));
        var order = inOrder(users);
        order.verify(users).findLockedById(4L);
        order.verify(users).findLockedById(8L);
        order.verify(users).findLockedById(19L);
        verify(users,times(3)).findLockedById(anyLong());
    }
}

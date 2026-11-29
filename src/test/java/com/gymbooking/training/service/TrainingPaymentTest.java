package com.gymbooking.training.service;

import com.gymbooking.auth.model.*;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.exception.*;
import com.gymbooking.payment.service.BookingPaymentService;
import com.gymbooking.rewards.service.RewardsService;
import com.gymbooking.training.mapper.*;
import com.gymbooking.training.model.*;
import com.gymbooking.training.repository.*;
import org.junit.jupiter.api.*;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class TrainingPaymentTest {
    final Instant start=Instant.parse("2027-01-01T10:00:00Z");
    final TrainingRepository trainings=mock(TrainingRepository.class);
    final BookingRepository bookings=mock(BookingRepository.class);
    final UserRepository users=mock(UserRepository.class);
    final RewardsService rewards=mock(RewardsService.class, withSettings().mockMaker(org.mockito.MockMakers.SUBCLASS));
    final BookingPaymentService payments=mock(BookingPaymentService.class, withSettings().mockMaker(org.mockito.MockMakers.SUBCLASS));
    TrainingEntity training;
    final User student=user(9,UserRole.STUDENT),trainer=user(8,UserRole.TRAINER),admin=user(1,UserRole.ADMIN);
    TrainingService service(Instant now) {var mapper=new TrainingMapper();return new TrainingService(trainings,bookings,users,mapper,new BookingMapper(mapper),rewards,Clock.fixed(now,ZoneOffset.UTC),payments);}
    User user(long id,UserRole role) {return new User(id,"e","f","l","n",role,true,start,start);}
    @BeforeEach void setup() {
        training=TrainingEntity.builder().id(42L).trainerId(8).startTime(start).endTime(start.plusSeconds(3600)).maxCapacity(1).status(TrainingStatus.OPEN).build();
        when(trainings.findLockedById(42L)).thenReturn(Optional.of(training));
        when(trainings.findById(42L)).thenReturn(Optional.of(training));
        when(users.getReferenceById(9L)).thenReturn(UserEntity.builder().id(9L).build());
        when(bookings.save(any())).thenAnswer(c->{BookingEntity b=c.getArgument(0);org.springframework.test.util.ReflectionTestUtils.setField(b,"id",17L);return b;});
    }
    @Test void activeDuplicateAndFullTrainingNeverCharge() {
        when(bookings.existsByTrainingIdAndStudentIdAndStatus(42,9,BookingStatus.CONFIRMED)).thenReturn(true);
        assertEquals("ALREADY_BOOKED",assertThrows(ConflictException.class,()->service(start.minusSeconds(1)).book(student,42,null,5L)).getCode());
        when(bookings.existsByTrainingIdAndStudentIdAndStatus(42,9,BookingStatus.CONFIRMED)).thenReturn(false);
        training.changeBookedCount(1,start);
        assertThrows(ConflictException.class,()->service(start.minusSeconds(1)).book(student,42,null,5L));
        verifyNoInteractions(payments);verify(bookings,never()).save(any());
    }
    @Test void quoteDoesNotReserveAndBookingChargesWithinTransaction() {
        service(start.minusSeconds(1)).quote(student,42,5L);assertEquals(0,training.getBookedCount());
        verify(bookings,never()).save(any());
        service(start.minusSeconds(1)).book(student,42,null,5L);assertEquals(1,training.getBookedCount());
        verify(payments).charge(any(BookingEntity.class),eq(5L));
    }
    @Test void cancellationRefundsOnceAndExactStartRejects() {
        var booking=BookingEntity.builder().id(17L).training(training).student(UserEntity.builder().id(9L).build()).status(BookingStatus.CONFIRMED).build();
        var ref=mock(BookingReference.class);when(ref.getStudentId()).thenReturn(9L);when(ref.getTrainingId()).thenReturn(42L);
        when(bookings.findReferenceById(17L)).thenReturn(Optional.of(ref));when(bookings.findById(17L)).thenReturn(Optional.of(booking));training.changeBookedCount(1,start);
        assertThrows(ConflictException.class,()->service(start).cancelBooking(student,17));verifyNoInteractions(payments);
        service(start.minusSeconds(1)).cancelBooking(student,17);service(start.minusSeconds(1)).cancelBooking(student,17);
        verify(payments,times(1)).refund(booking);assertEquals(0,training.getBookedCount());
    }
    @Test void cancelRefundsBeforeBulkCancellationAndDeleteRefundsBeforeCascade() {
        service(start.minusSeconds(1)).cancel(admin,42,null);service(start.minusSeconds(1)).cancel(admin,42,null);
        var order=inOrder(payments,bookings);order.verify(payments).refundTraining(42);order.verify(bookings).cancelForTraining(eq(42L),any());
        verify(payments,times(1)).refundTraining(42);
        service(start).delete(admin,42);
        var deletion=inOrder(payments,trainings);deletion.verify(payments,times(2)).refundTraining(42);deletion.verify(trainings).delete(training);
    }
    @Test void completionPaysOnceButDisabledProgramNeverAwardsStars() {
        training=TrainingEntity.builder().id(42L).trainerId(8).startTime(start).endTime(start.plusSeconds(3600)).status(TrainingStatus.OPEN).rewardsEnabled(false).build();
        when(trainings.findLockedById(42L)).thenReturn(Optional.of(training));
        service(start.plusSeconds(3600)).complete(trainer,42,null);service(start.plusSeconds(3601)).complete(trainer,42,null);
        verify(payments,times(1)).settle(eq(training),anyList());verifyNoInteractions(rewards);
    }
    @Test void failedChargeRollsBackBookingAndCapacityUsingTransactionInterceptor() {
        doThrow(new ConflictException("INSUFFICIENT_FUNDS","Insufficient")).when(payments).charge(any(),any());
        var manager=mock(org.springframework.transaction.PlatformTransactionManager.class);
        var status=mock(org.springframework.transaction.TransactionStatus.class);when(manager.getTransaction(any())).thenReturn(status);
        var factory=new org.springframework.aop.framework.ProxyFactory(service(start.minusSeconds(1)));
        factory.addAdvice(new org.springframework.transaction.interceptor.TransactionInterceptor(manager,new org.springframework.transaction.annotation.AnnotationTransactionAttributeSource()));
        assertThrows(ConflictException.class,()->((TrainingService)factory.getProxy()).book(student,42,null,5L));
        verify(manager).rollback(status);verify(manager,never()).commit(any());assertEquals(0,training.getBookedCount());
    }
}

package com.gymbooking.rewards;

import com.gymbooking.auth.model.*;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.exception.*;
import com.gymbooking.rewards.dto.PurchaseRequest;
import com.gymbooking.rewards.model.*;
import com.gymbooking.rewards.repository.*;
import com.gymbooking.rewards.service.*;
import org.junit.jupiter.api.*;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class TrainerRewardsTest {
    final UserRepository users=mock(UserRepository.class);
    final TrainerRewardBalanceRepository balances=mock(TrainerRewardBalanceRepository.class);
    final TrainerDiscountRepository discounts=mock(TrainerDiscountRepository.class);
    final RewardBalanceRepository legacy=mock(RewardBalanceRepository.class);
    final RewardPurchaseRepository legacyPurchases=mock(RewardPurchaseRepository.class);
    final RewardsService service=new RewardsService(users,legacy,legacyPurchases,new DiscountCatalog(),Clock.systemUTC(),balances,discounts);
    final User student=new User(9,"e","f","l","n",UserRole.STUDENT,true,Instant.EPOCH,Instant.EPOCH);
    final TrainerRewardBalanceEntity balance=TrainerRewardBalanceEntity.builder().studentId(9).trainerId(8).stars(12).build();
    final List<TrainerDiscountEntity> stored=new ArrayList<>();
    @BeforeEach void setup() {
        when(users.findLockedById(9L)).thenReturn(Optional.of(UserEntity.builder().id(9L).build()));
        when(users.existsByIdAndRoleAndVerifiedTrue(anyLong(),eq(UserRole.TRAINER))).thenReturn(true);
        when(balances.findByStudentIdAndTrainerId(9,8)).thenReturn(Optional.of(balance));
        when(discounts.save(any())).thenAnswer(c->{TrainerDiscountEntity d=c.getArgument(0);org.springframework.test.util.ReflectionTestUtils.setField(d,"id",5L);stored.add(d);return d;});
        when(discounts.findByStudentIdAndRequestId(eq(9L),any())).thenAnswer(c->stored.stream().filter(d->d.getRequestId().equals(c.getArgument(1))).findFirst());
        when(discounts.findByStudentIdAndTrainerIdAndConsumedFalse(9,8)).thenAnswer(c->stored.stream().filter(d->!d.isConsumed()).toList());
    }
    @Test void purchaseIsScopedAndRetryCannotSpendAgainOrChangeTrainer() {
        UUID id=UUID.randomUUID();
        service.purchase(student,8,new PurchaseRequest(25,id));
        service.purchase(student,8,new PurchaseRequest(25,id));
        assertEquals(1,balance.getStars());assertEquals(1,stored.size());
        assertEquals(1,service.my(student,8).discounts().stream().filter(d->d.percent()==25).findFirst().orElseThrow().availableCount());
        assertThrows(ConflictException.class,()->service.purchase(student,7,new PurchaseRequest(25,id)));
        verifyNoInteractions(legacy,legacyPurchases);
    }
    @Test void discountOwnershipConsumptionAndRestoration() {
        var d=TrainerDiscountEntity.builder().id(5L).studentId(9).trainerId(8).percent(100).build();
        when(discounts.findById(5L)).thenReturn(Optional.of(d));
        assertThrows(ConflictException.class,()->service.discountPercent(9,7,5));
        assertThrows(ConflictException.class,()->service.discountPercent(10,8,5));
        assertEquals(100,service.discountPercent(9,8,5));
        service.consumeDiscount(9,8,5);
        assertThrows(ConflictException.class,()->service.discountPercent(9,8,5));
        service.restoreDiscount(9,5);assertEquals(100,service.discountPercent(9,8,5));
    }
    @Test void scopedAwardDoesNotTouchLegacyAndLocksInOrder() {
        when(users.findLockedById(10L)).thenReturn(Optional.of(UserEntity.builder().id(10L).build()));
        when(balances.findByStudentIdAndTrainerId(10,8)).thenReturn(Optional.empty());
        when(balances.save(any())).thenAnswer(c->c.getArgument(0));
        service.awardAttendance(8,List.of(10L,9L,10L));
        assertEquals(13,balance.getStars());
        var order=inOrder(users);order.verify(users).findLockedById(9L);order.verify(users).findLockedById(10L);
        verifyNoInteractions(legacy,legacyPurchases);
    }
}

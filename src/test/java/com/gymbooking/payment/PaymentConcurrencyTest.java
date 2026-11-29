package com.gymbooking.payment;

import com.gymbooking.payment.service.Money;
import com.gymbooking.payment.service.WalletService;
import com.gymbooking.payment.service.BookingPaymentService;
import com.gymbooking.payment.model.WalletEntity;
import com.gymbooking.payment.model.WalletOperationEntity;
import com.gymbooking.payment.model.BookingPaymentEntity;
import com.gymbooking.payment.repository.WalletRepository;
import com.gymbooking.payment.repository.WalletOperationRepository;
import com.gymbooking.payment.repository.BookingPaymentRepository;
import com.gymbooking.payment.dto.WalletRequest;

import com.gymbooking.auth.model.*;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.exception.ConflictException;
import com.gymbooking.rewards.model.TrainerDiscountEntity;
import com.gymbooking.rewards.repository.*;
import com.gymbooking.rewards.service.*;
import com.gymbooking.training.model.*;
import org.junit.jupiter.api.*;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class PaymentConcurrencyTest {
    final UserRepository users=mock(UserRepository.class);
    final WalletRepository wallets=mock(WalletRepository.class);
    final WalletOperationRepository operations=mock(WalletOperationRepository.class);
    final BookingPaymentRepository payments=mock(BookingPaymentRepository.class);
    final TrainerDiscountRepository discounts=mock(TrainerDiscountRepository.class);
    final WalletEntity wallet=WalletEntity.builder().userId(9L).balance(new BigDecimal("4000.00")).build();
    final List<BookingPaymentEntity> stored=new ArrayList<>();
    final Map<UUID,WalletOperationEntity> requests=new HashMap<>();
    final TrainerDiscountEntity discount=TrainerDiscountEntity.builder().id(5L).studentId(9).trainerId(8).percent(25).build();
    final WalletService walletService=new WalletService(users,wallets,operations,Clock.systemUTC());
    final RewardsService rewards=new RewardsService(users,mock(RewardBalanceRepository.class),mock(RewardPurchaseRepository.class),new DiscountCatalog(),Clock.systemUTC(),mock(TrainerRewardBalanceRepository.class),discounts);
    final BookingPaymentService paymentService=new BookingPaymentService(users,walletService,rewards,payments,Clock.systemUTC());
    final ReentrantLock userLock=new ReentrantLock();
    final PlatformTransactionManager transactions=mock(PlatformTransactionManager.class);

    @BeforeEach void setup() {
        when(wallets.findById(9L)).thenReturn(Optional.of(wallet));
        when(discounts.findById(5L)).thenReturn(Optional.of(discount));
        when(payments.save(any())).thenAnswer(c->{BookingPaymentEntity p=c.getArgument(0);stored.add(p);return p;});
        when(operations.findByUserIdAndRequestId(eq(9L),any())).thenAnswer(c->Optional.ofNullable(requests.get(c.getArgument(1))));
        when(operations.save(any())).thenAnswer(c->{WalletOperationEntity op=c.getArgument(0);requests.put(op.getRequestId(),op);return op;});
        when(users.findLockedById(9L)).thenAnswer(c->{userLock.lock();return Optional.of(UserEntity.builder().id(9L).build());});
        when(transactions.getTransaction(any())).thenAnswer(c->new SimpleTransactionStatus());
        org.mockito.stubbing.Answer<Void> release=c->{while(userLock.isHeldByCurrentThread()) userLock.unlock();return null;};
        doAnswer(release).when(transactions).commit(any());doAnswer(release).when(transactions).rollback(any());
    }

    @Test void differentTrainingsCannotSpendSameMoneyTwice() throws Exception {
        var proxy=proxy(paymentService,BookingPaymentService.class);
        var outcomes=race(()->charge(proxy,booking(42),null),()->charge(proxy,booking(43),null));
        assertEquals(1,Collections.frequency(outcomes,"OK"));assertEquals(1,Collections.frequency(outcomes,"INSUFFICIENT_FUNDS"));
        assertEquals(Money.ZERO,wallet.getBalance());assertEquals(1,stored.size());
    }
    @Test void differentTrainingsCannotConsumeSameDiscountTwice() throws Exception {
        wallet.credit(new BigDecimal("6000.00"));
        var proxy=proxy(paymentService,BookingPaymentService.class);
        var outcomes=race(()->charge(proxy,booking(42),5L),()->charge(proxy,booking(43),5L));
        assertEquals(1,Collections.frequency(outcomes,"OK"));assertEquals(1,Collections.frequency(outcomes,"DISCOUNT_UNAVAILABLE"));
        assertEquals(new BigDecimal("7000.00"),wallet.getBalance());assertTrue(discount.isConsumed());assertEquals(1,stored.size());
    }
    @Test void simultaneousWalletRetriesCreditOnlyOnce() throws Exception {
        var proxy=proxy(walletService,WalletService.class);
        var user=user(UserRole.STUDENT);var request=new WalletRequest(new BigDecimal("1000.00"),UUID.randomUUID());
        race(()->{proxy.topUp(user,request);return "OK";},()->{proxy.topUp(user,request);return "OK";});
        assertEquals(new BigDecimal("5000.00"),wallet.getBalance());assertEquals(1,requests.size());
    }
    @Test void concurrentWithdrawalsCannotOverdraw() throws Exception {
        var proxy=proxy(walletService,WalletService.class);
        Supplier<String> withdraw=()->{try {proxy.withdraw(user(UserRole.TRAINER),new WalletRequest(new BigDecimal("3000"),UUID.randomUUID()));return "OK";}catch(ConflictException e){return e.getCode();}};
        var outcomes=race(withdraw,withdraw);
        assertEquals(1,Collections.frequency(outcomes,"OK"));assertEquals(1,Collections.frequency(outcomes,"INSUFFICIENT_FUNDS"));
        assertEquals(new BigDecimal("1000.00"),wallet.getBalance());
    }
    BookingEntity booking(long trainingId) {
        return BookingEntity.builder().id(trainingId).student(UserEntity.builder().id(9L).build())
                .training(TrainingEntity.builder().id(trainingId).trainerId(8).price(new BigDecimal("4000.00")).build()).build();
    }
    User user(UserRole role) {return new User(9,"e","f","l","n",role,true,Instant.EPOCH,Instant.EPOCH);}
    String charge(BookingPaymentService proxy,BookingEntity booking,Long discountId) {
        try {proxy.charge(booking,discountId);return "OK";}catch(ConflictException e){return e.getCode();}
    }
    <T> T proxy(T target,Class<T> type) {
        var factory=new ProxyFactory(target);factory.addAdvice(new TransactionInterceptor(transactions,new AnnotationTransactionAttributeSource()));
        return type.cast(factory.getProxy());
    }
    // Unit doubles model transaction-scoped row locks, without a database or Spring context.
    List<String> race(Supplier<String> a,Supplier<String> b) throws Exception {
        var ready=new CountDownLatch(2);var start=new CountDownLatch(1);
        try(var executor=Executors.newFixedThreadPool(2)) {
            List<Future<String>> futures=new ArrayList<>();
            for(var action:List.of(a,b)) futures.add(executor.submit(()->{ready.countDown();assertTrue(start.await(5,TimeUnit.SECONDS));return action.get();}));
            assertTrue(ready.await(5,TimeUnit.SECONDS));start.countDown();
            return List.of(futures.get(0).get(5,TimeUnit.SECONDS),futures.get(1).get(5,TimeUnit.SECONDS));
        } finally {start.countDown();}
    }
}

package com.gymbooking.rewards;

import com.gymbooking.auth.model.*;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.exception.*;
import com.gymbooking.rewards.dto.PurchaseRequest;
import com.gymbooking.rewards.model.*;
import com.gymbooking.rewards.repository.*;
import com.gymbooking.rewards.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RewardsServiceTest {
    private static final Instant NOW = Instant.parse("2027-03-01T15:00:00Z");
    private final UserRepository users = mock(UserRepository.class);
    private final RewardBalanceRepository balances = mock(RewardBalanceRepository.class);
    private final RewardPurchaseRepository purchases = mock(RewardPurchaseRepository.class);
    private final Map<Long, RewardBalanceEntity> storedBalances = new HashMap<>();
    private final List<RewardPurchaseEntity> storedPurchases = new ArrayList<>();
    private final RewardsService service = new RewardsService(users, balances, purchases,
            new DiscountCatalog(), Clock.fixed(NOW, ZoneOffset.UTC), mock(TrainerRewardBalanceRepository.class), mock(TrainerDiscountRepository.class));
    private final User student = user(9, UserRole.STUDENT, true);

    @BeforeEach
    void storage() {
        when(users.findLockedById(anyLong())).thenAnswer(call -> Optional.of(UserEntity.builder()
                .id(call.getArgument(0)).role(UserRole.STUDENT).verified(true).build()));
        when(balances.findById(anyLong())).thenAnswer(call -> Optional.ofNullable(storedBalances.get(call.getArgument(0))));
        when(balances.save(any())).thenAnswer(call -> {
            RewardBalanceEntity balance = call.getArgument(0);
            storedBalances.put(balance.getStudentId(), balance);
            return balance;
        });
        when(purchases.findByStudentIdAndRequestId(anyLong(), any())).thenAnswer(call -> storedPurchases.stream()
                .filter(p -> p.getStudentId() == (long) call.getArgument(0) && p.getRequestId().equals(call.getArgument(1)))
                .findFirst());
        when(purchases.save(any())).thenAnswer(call -> {
            RewardPurchaseEntity purchase = call.getArgument(0);
            storedPurchases.add(purchase);
            return purchase;
        });
        when(purchases.countDiscounts(anyLong())).thenAnswer(call -> storedPurchases.stream()
                .filter(p -> p.getStudentId() == (long) call.getArgument(0))
                .collect(java.util.stream.Collectors.groupingBy(RewardPurchaseEntity::getPercent,
                        java.util.stream.Collectors.counting())).entrySet().stream()
                .map(entry -> {
                    DiscountCount count = mock(DiscountCount.class);
                    when(count.getPercent()).thenReturn(entry.getKey());
                    when(count.getAvailableCount()).thenReturn(entry.getValue());
                    return count;
                }).toList());
    }

    @Test
    void firstReadIsZeroWithAllFiveOffersAndDoesNotCreateBalance() {
        var result = service.my(student);
        assertEquals(0, result.stars());
        assertEquals(List.of(10, 25, 50, 75, 100), result.discounts().stream().map(RewardsSnapshot.Discount::percent).toList());
        assertEquals(List.of(5, 11, 20, 27, 35), result.discounts().stream().map(RewardsSnapshot.Discount::priceStars).toList());
        assertTrue(result.discounts().stream().allMatch(d -> d.availableCount() == 0));
        InOrder order = inOrder(users, balances, purchases);
        order.verify(users).findLockedById(9);
        order.verify(balances).findById(9L);
        order.verify(purchases).countDiscounts(9);
        verify(balances, never()).save(any());
    }

    @Test
    void elevenStarsPurchaseAndRetryEvenWhenBalanceIsZero() {
        seed(9, 11);
        var request = request(25);
        var result = service.purchase(student, request);
        assertEquals(0, result.stars());
        assertEquals(1, result.discounts().get(1).availableCount());
        assertEquals(result, service.purchase(student, request));
        assertEquals(1, storedPurchases.size());
        assertEquals(11, storedPurchases.getFirst().getPriceStars());
        assertEquals(request.requestId(), storedPurchases.getFirst().getRequestId());
        assertEquals(NOW, storedPurchases.getFirst().getCreatedAt());
        InOrder order = inOrder(users, balances, purchases);
        order.verify(users).findLockedById(9);
        order.verify(purchases).findByStudentIdAndRequestId(9, request.requestId());
        order.verify(balances).findById(9L);
        order.verify(purchases).save(any());
        verify(purchases, times(1)).save(any());
    }

    @Test
    void twoDifferentKeysBuyTwoIdenticalDiscounts() {
        seed(9, 22);
        service.purchase(student, request(25));
        var result = service.purchase(student, request(25));
        assertEquals(0, result.stars());
        assertEquals(2, result.discounts().get(1).availableCount());
        assertEquals(2, storedPurchases.size());
    }

    @ParameterizedTest
    @CsvSource({"10,5", "25,11", "50,20", "75,27", "100,35"})
    void purchaseUsesThePriceShownInTheCatalog(int percent, int price) {
        seed(9, price);
        var result = service.purchase(student, request(percent));
        var discount = result.discounts().stream().filter(d -> d.percent() == percent).findFirst().orElseThrow();
        assertEquals(price, discount.priceStars());
        assertEquals(price, storedPurchases.getFirst().getPriceStars());
        assertEquals(1, discount.availableCount());
        assertEquals(0, result.stars());
    }

    @Test
    void keysAreScopedToStudentAndRetriesReturnTheCurrentSnapshot() {
        seed(9, 5);
        seed(12, 5);
        var request = request(10);
        service.purchase(student, request);
        service.purchase(user(12, UserRole.STUDENT, true), request);
        service.awardAttendance(List.of(9L));
        var retry = service.purchase(student, request);
        assertEquals(1, retry.stars());
        assertEquals(1, retry.discounts().getFirst().availableCount());
        assertEquals(2, storedPurchases.size());
        assertEquals(0, service.my(user(12, UserRole.STUDENT, true)).stars());
    }

    @Test
    void insufficientStarsDoesNotConsumeTheRequestId() {
        seed(9, 4);
        var request = request(10);
        assertThrows(ConflictException.class, () -> service.purchase(student, request));
        service.awardAttendance(List.of(9L));
        assertEquals(0, service.purchase(student, request).stars());
        assertEquals(1, storedPurchases.size());
    }

    @Test
    void insufficientStarsAndUnknownNominalDoNotChangeAnything() {
        seed(9, 4);
        assertEquals("INSUFFICIENT_STARS", assertThrows(ConflictException.class,
                () -> service.purchase(student, request(10))).getCode());
        assertThrows(RequestValidationException.class, () -> service.purchase(student, request(15)));
        assertEquals(4, storedBalances.get(9L).getStars());
        assertTrue(storedPurchases.isEmpty());
        verify(purchases, never()).save(any());
        verify(balances, never()).save(any());
    }

    @Test
    void conflictingKeyIsCheckedBeforeReadingBalance() {
        seed(9, 11);
        var request = request(25);
        service.purchase(student, request);
        clearInvocations(users, balances, purchases);
        assertEquals("IDEMPOTENCY_CONFLICT", assertThrows(ConflictException.class,
                () -> service.purchase(student, new PurchaseRequest(10, request.requestId()))).getCode());
        InOrder order = inOrder(users, purchases);
        order.verify(users).findLockedById(9);
        order.verify(purchases).findByStudentIdAndRequestId(9, request.requestId());
        verifyNoInteractions(balances);
        verify(purchases, never()).save(any());
        assertEquals(0, storedBalances.get(9L).getStars());
        assertEquals(1, storedPurchases.size());
    }

    @Test
    void attendanceUsesSortedDistinctUserLocksBeforeBalanceCreationAndAccumulatesAcrossCalls() {
        service.awardAttendance(List.of(12L, 9L, 12L));
        InOrder order = inOrder(users, balances);
        order.verify(users).findLockedById(9);
        order.verify(users).findLockedById(12);
        order.verify(balances).findById(9L);
        order.verify(balances).save(any());
        order.verify(balances).findById(12L);
        order.verify(balances).save(any());
        service.awardAttendance(List.of(9L)); // A different trainer/training shares the same balance.
        assertEquals(2, service.my(student).stars());
        assertEquals(1, service.my(user(12, UserRole.STUDENT, true)).stars());
    }

    @Test
    void personalOperationsUseOnlyTheirPrincipalAndRejectOtherRolesAndUnverifiedEmail() {
        seed(12, 35);
        assertEquals(0, service.my(student).stars());
        for (var role : List.of(UserRole.TRAINER, UserRole.ADMIN)) {
            assertThrows(ForbiddenException.class, () -> service.my(user(9, role, true)));
            assertThrows(ForbiddenException.class, () -> service.purchase(user(9, role, true), request(10)));
        }
        assertEquals("EMAIL_NOT_VERIFIED", assertThrows(ForbiddenException.class,
                () -> service.my(user(9, UserRole.STUDENT, false))).getCode());
        assertThrows(ForbiddenException.class,
                () -> service.purchase(user(9, UserRole.STUDENT, false), request(10)));
        assertEquals(35, storedBalances.get(12L).getStars());
    }

    @Test
    void failedPurchaseRequestsDoNotCreateAnInitialBalance() {
        assertThrows(ConflictException.class, () -> service.purchase(student, request(10)));
        assertTrue(storedBalances.isEmpty());
        assertTrue(storedPurchases.isEmpty());
    }

    @Test
    void concurrentPurchasesSerializeUnderTheSameStudentLock() throws Exception {
        seed(9, 5);
        var proxy = withTransactionScopedUserLock();
        var outcomes = race(() -> purchaseOutcome(proxy, request(10)), () -> purchaseOutcome(proxy, request(10)));
        assertEquals(1, outcomes.stream().filter("OK"::equals).count());
        assertEquals(1, outcomes.stream().filter("INSUFFICIENT_STARS"::equals).count());
        assertEquals(0, storedBalances.get(9L).getStars());
        assertEquals(1, storedPurchases.size());
    }

    @Test
    void concurrentPurchaseAndAttendanceKeepBothChanges() throws Exception {
        seed(9, 5);
        var proxy = withTransactionScopedUserLock();
        race(() -> purchaseOutcome(proxy, request(10)), () -> {
            proxy.awardAttendance(List.of(9L));
            return "AWARDED";
        });
        assertEquals(1, storedBalances.get(9L).getStars());
        assertEquals(1, storedPurchases.size());
    }

    @Test
    void concurrentRetryIssuesOnlyOneDiscount() throws Exception {
        seed(9, 5);
        var proxy = withTransactionScopedUserLock();
        var request = request(10);
        assertEquals(List.of("OK", "OK"), race(() -> purchaseOutcome(proxy, request), () -> purchaseOutcome(proxy, request)));
        assertEquals(0, storedBalances.get(9L).getStars());
        assertEquals(1, storedPurchases.size());
    }

    @Test
    void concurrentFirstAwardsCreateOneBalanceAndKeepBothStars() throws Exception {
        var proxy = withTransactionScopedUserLock();
        Supplier<String> award = () -> {
            proxy.awardAttendance(List.of(9L));
            return "AWARDED";
        };
        race(award, award);
        assertEquals(2, storedBalances.get(9L).getStars());
        verify(balances, times(1)).save(any());
    }

    @Test
    void failureForLaterStudentRequestsRollbackOfAllAwards() {
        seed(9, 0);
        seed(12, Long.MAX_VALUE);
        var manager = mock(PlatformTransactionManager.class);
        var status = new SimpleTransactionStatus();
        when(manager.getTransaction(any())).thenReturn(status);
        var factory = new ProxyFactory(service);
        factory.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
        assertThrows(ArithmeticException.class,
                () -> ((RewardsService) factory.getProxy()).awardAttendance(List.of(12L, 9L)));
        InOrder order = inOrder(users, balances, manager);
        order.verify(users).findLockedById(9);
        order.verify(users).findLockedById(12);
        order.verify(balances).findById(9L);
        order.verify(balances).findById(12L);
        order.verify(manager).rollback(status);
        verify(manager, never()).commit(any());
    }

    @Test
    void transactionBoundariesKeepAwardsInCompletionAndRollbackFailedPurchase() throws Exception {
        var attributes = new AnnotationTransactionAttributeSource();
        assertEquals(org.springframework.transaction.TransactionDefinition.PROPAGATION_MANDATORY,
                attributes.getTransactionAttribute(RewardsService.class.getMethod("awardAttendance", List.class),
                        RewardsService.class).getPropagationBehavior());
        seed(9, 5);
        doThrow(new IllegalStateException("write failed")).when(purchases).save(any());
        var manager = mock(PlatformTransactionManager.class);
        var status = new SimpleTransactionStatus();
        when(manager.getTransaction(any())).thenReturn(status);
        var factory = new ProxyFactory(service);
        factory.addAdvice(new TransactionInterceptor(manager, attributes));
        assertThrows(IllegalStateException.class,
                () -> ((RewardsService) factory.getProxy()).purchase(student, request(10)));
        verify(manager).rollback(status);
        verify(manager, never()).commit(any());
    }

    // Isolated transaction/row-lock doubles: no Spring application or database is started.
    // These tests exercise interleavings and the service's lock use, not PostgreSQL locking itself.
    private RewardsService withTransactionScopedUserLock() {
        var lock = new ReentrantLock();
        var acquired = ThreadLocal.withInitial(() -> false);
        when(users.findLockedById(9)).thenAnswer(call -> {
            lock.lock();
            acquired.set(true);
            return Optional.of(UserEntity.builder().id(9L).role(UserRole.STUDENT).verified(true).build());
        });
        var manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        org.mockito.stubbing.Answer<Void> release = call -> {
            if (acquired.get()) {
                acquired.remove();
                lock.unlock();
            }
            return null;
        };
        doAnswer(release).when(manager).commit(any());
        doAnswer(release).when(manager).rollback(any());
        var factory = new ProxyFactory(service);
        factory.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
        return (RewardsService) factory.getProxy();
    }

    private String purchaseOutcome(RewardsService proxy, PurchaseRequest request) {
        try {
            proxy.purchase(student, request);
            return "OK";
        } catch (ConflictException failure) {
            return failure.getCode();
        }
    }

    private List<String> race(Supplier<String> first, Supplier<String> second) throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            List<Future<String>> futures = new ArrayList<>();
            for (var action : List.of(first, second)) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    assertTrue(start.await(5, TimeUnit.SECONDS));
                    return action.get();
                }));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            return List.of(futures.get(0).get(5, TimeUnit.SECONDS), futures.get(1).get(5, TimeUnit.SECONDS));
        } finally {
            start.countDown();
        }
    }

    private void seed(long studentId, long stars) {
        storedBalances.put(studentId, RewardBalanceEntity.builder().studentId(studentId).stars(stars).build());
    }

    private static PurchaseRequest request(int percent) { return new PurchaseRequest(percent, UUID.randomUUID()); }

    private static User user(long id, UserRole role, boolean verified) {
        return new User(id, "student@example.test", "First", "Last", "Nick", role, verified, NOW, NOW);
    }
}

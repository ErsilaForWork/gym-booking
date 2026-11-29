package com.gymbooking.payment;

import com.gymbooking.payment.service.Money;
import com.gymbooking.payment.service.WalletService;
import com.gymbooking.payment.model.WalletEntity;
import com.gymbooking.payment.model.WalletOperationEntity;
import com.gymbooking.payment.repository.WalletRepository;
import com.gymbooking.payment.repository.WalletOperationRepository;
import com.gymbooking.payment.dto.WalletRequest;

import com.gymbooking.auth.model.*;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.exception.*;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class WalletServiceTest {
    final UserRepository users = mock(UserRepository.class);
    final WalletRepository wallets = mock(WalletRepository.class);
    final WalletOperationRepository operations = mock(WalletOperationRepository.class);
    final WalletEntity wallet = WalletEntity.builder().userId(9L).balance(new BigDecimal("5000.00")).build();
    final WalletService service = new WalletService(users, wallets, operations, Clock.systemUTC());
    final Map<UUID, WalletOperationEntity> stored = new HashMap<>();

    @BeforeEach void setup() {
        when(users.findLockedById(9L)).thenReturn(Optional.of(UserEntity.builder().id(9L).build()));
        when(wallets.findById(9L)).thenReturn(Optional.of(wallet));
        when(operations.findByUserIdAndRequestId(eq(9L), any())).thenAnswer(c -> Optional.ofNullable(stored.get(c.getArgument(1))));
        when(operations.save(any())).thenAnswer(c -> { WalletOperationEntity op = c.getArgument(0); stored.put(op.getRequestId(), op); return op; });
    }
    User user(UserRole role, boolean verified) { return new User(9,"e","f","l","n",role,verified,Instant.EPOCH,Instant.EPOCH); }
    @Test void topupAndRetryChangeBalanceOnceAndReturnOriginalReceipt() {
        UUID id = UUID.randomUUID();
        var request = new WalletRequest(new BigDecimal("1000"), id);
        var receipt = service.topUp(user(UserRole.STUDENT,true), request);
        assertEquals(new BigDecimal("6000.00"), wallet.getBalance());
        wallet.credit(new BigDecimal("30.00"));
        assertEquals(receipt, service.topUp(user(UserRole.STUDENT,true), request));
        assertEquals(new BigDecimal("6030.00"), wallet.getBalance());
        verify(operations,times(1)).save(any());
        var order = inOrder(users, operations, wallets);
        order.verify(users).findLockedById(9L);
        order.verify(operations).findByUserIdAndRequestId(9L,id);
        order.verify(wallets).findById(9L);
    }
    @Test void withdrawRetryAndPayloadConflict() {
        UUID id = UUID.randomUUID();
        service.withdraw(user(UserRole.TRAINER,true),new WalletRequest(new BigDecimal("5000"),id));
        service.withdraw(user(UserRole.TRAINER,true),new WalletRequest(new BigDecimal("5000.00"),id));
        assertEquals(new BigDecimal("0.00"),wallet.getBalance());
        assertEquals("IDEMPOTENCY_CONFLICT", assertThrows(ConflictException.class, () -> service.withdraw(user(UserRole.TRAINER,true),new WalletRequest(BigDecimal.ONE,id))).getCode());
    }
    @Test void rejectsOverdraftInvalidMoneyAndWrongRoleWithoutChanges() {
        assertThrows(ConflictException.class, () -> service.withdraw(user(UserRole.TRAINER,true),new WalletRequest(new BigDecimal("5000.01"),UUID.randomUUID())));
        for (String invalid : List.of("0","-1","0.001","100000000000000000")) {
            assertThrows(RequestValidationException.class, () -> service.topUp(user(UserRole.STUDENT,true),new WalletRequest(new BigDecimal(invalid),UUID.randomUUID())));
        }
        assertThrows(ForbiddenException.class, () -> service.topUp(user(UserRole.TRAINER,true),new WalletRequest(BigDecimal.ONE,UUID.randomUUID())));
        assertThrows(ForbiddenException.class, () -> service.withdraw(user(UserRole.STUDENT,true),new WalletRequest(BigDecimal.ONE,UUID.randomUUID())));
        assertThrows(ForbiddenException.class, () -> service.balance(user(UserRole.ADMIN,true)));
        assertThrows(ForbiddenException.class, () -> service.balance(user(UserRole.STUDENT,false)));
        assertEquals(new BigDecimal("5000.00"),wallet.getBalance());
        verify(operations,never()).save(any());
    }
    @Test void absentWalletIsZeroAndReadingDoesNotCreateIt() {
        when(wallets.findById(9L)).thenReturn(Optional.empty());
        assertEquals(new BigDecimal("0.00"),service.balance(user(UserRole.STUDENT,true)).balance());
        verify(wallets,never()).save(any());
    }
    @Test void accumulatedBalanceAndSettlementCanExceedOneRequestLimit() {
        // A student may top up after paying. A later refund must still fit their wallet.
        service.creditLocked(9,Money.MAX);
        assertEquals(Money.MAX.add(new BigDecimal("5000.00")),wallet.getBalance());
        // Completing a large roster credits the sum, rather than one payment's input limit.
        service.creditLocked(9,Money.MAX.multiply(new BigDecimal("2")));
        assertEquals(Money.MAX.multiply(new BigDecimal("3")).add(new BigDecimal("5000.00")),wallet.getBalance());
    }
}

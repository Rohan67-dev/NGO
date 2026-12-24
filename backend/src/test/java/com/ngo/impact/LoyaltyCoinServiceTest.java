package com.ngo.impact;

import com.ngo.impact.entity.LoyaltyCoinLedger;
import com.ngo.impact.entity.Order;
import com.ngo.impact.entity.User;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.repository.LoyaltyCoinLedgerRepository;
import com.ngo.impact.repository.OrderRepository;
import com.ngo.impact.repository.UserRepository;
import com.ngo.impact.service.LoyaltyCoinService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LoyaltyCoinServiceTest {

    private UserRepository userRepository;
    private OrderRepository orderRepository;
    private LoyaltyCoinLedgerRepository ledgerRepository;
    private LoyaltyCoinService service;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        orderRepository = mock(OrderRepository.class);
        ledgerRepository = mock(LoyaltyCoinLedgerRepository.class);
        service = new LoyaltyCoinService(userRepository, orderRepository, ledgerRepository);
        ReflectionTestUtils.setField(service, "earnPerRupees", new BigDecimal("100"));
        ReflectionTestUtils.setField(service, "coinValueRupees", new BigDecimal("1"));
    }

    @Test
    void earnsOneCoinPerHundredRupeesFloored() {
        assertThat(service.calculateEarnedCoins(new BigDecimal("99.99"))).isEqualTo(0);
        assertThat(service.calculateEarnedCoins(new BigDecimal("100.00"))).isEqualTo(1);
        assertThat(service.calculateEarnedCoins(new BigDecimal("499.50"))).isEqualTo(4);
        assertThat(service.calculateEarnedCoins(new BigDecimal("1250.00"))).isEqualTo(12);
    }

    @Test
    void debitBlocksInsufficientBalance() {
        User user = User.builder().id(1L).coinBalance(20).build();
        Order order = Order.builder().id(10L).orderNumber("ORD-1").build();
        assertThatThrownBy(() -> service.debitForOrder(user, order, 25, new BigDecimal("500.00")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Insufficient loyalty coins");
    }

    @Test
    void debitDeductsAndRecordsLedgerLeavingMinimumOneRupee() {
        User user = User.builder().id(1L).coinBalance(200).build();
        Order order = Order.builder().id(10L).orderNumber("ORD-1").build();
        int deducted = service.debitForOrder(user, order, 150, new BigDecimal("100.00"));
        assertThat(deducted).isEqualTo(99);
        assertThat(user.getCoinBalance()).isEqualTo(101);
        verify(ledgerRepository).save(any(LoyaltyCoinLedger.class));
    }

    @Test
    void creditEarnedOnDeliveryIsIdempotent() {
        User user = User.builder().id(1L).coinBalance(10).build();
        Order order = Order.builder().id(10L).orderNumber("ORD-1").user(user).coinsEarned(5).build();
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(ledgerRepository.existsByOrderIdAndEntryType(10L, LoyaltyCoinLedger.EntryType.EARN)).thenReturn(false, true);

        service.creditEarnedOnDelivery(order);
        service.creditEarnedOnDelivery(order);

        assertThat(user.getCoinBalance()).isEqualTo(15);
        verify(ledgerRepository, times(1)).save(any(LoyaltyCoinLedger.class));
    }

    @Test
    void reverseRestoresRedeemedAndDeductsEarnedIdempotently() {
        User user = User.builder().id(1L).coinBalance(50).build();
        Order order = Order.builder().id(10L).orderNumber("ORD-1").user(user).coinsRedeemed(20).coinsEarned(5).build();
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(ledgerRepository.existsByOrderIdAndEntryType(10L, LoyaltyCoinLedger.EntryType.REDEEM)).thenReturn(true);
        when(ledgerRepository.existsByOrderIdAndEntryType(10L, LoyaltyCoinLedger.EntryType.REVERSAL_REDEEM)).thenReturn(false);
        when(ledgerRepository.existsByOrderIdAndEntryType(10L, LoyaltyCoinLedger.EntryType.EARN)).thenReturn(true);
        when(ledgerRepository.existsByOrderIdAndEntryType(10L, LoyaltyCoinLedger.EntryType.REVERSAL_EARN)).thenReturn(false);

        service.reverseForOrder(order, "order refunded");

        assertThat(user.getCoinBalance()).isEqualTo(65);
        verify(ledgerRepository, times(2)).save(any(LoyaltyCoinLedger.class));
    }
}

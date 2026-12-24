package com.ngo.impact.service;

import com.ngo.impact.dto.LoyaltySummaryDTO;
import com.ngo.impact.entity.LoyaltyCoinLedger;
import com.ngo.impact.entity.Order;
import com.ngo.impact.entity.User;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.exception.ResourceNotFoundException;
import com.ngo.impact.repository.LoyaltyCoinLedgerRepository;
import com.ngo.impact.repository.OrderRepository;
import com.ngo.impact.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Server-side Loyalty Coins engine with pessimistic row locking and an append-only ledger.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LoyaltyCoinService {

    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final LoyaltyCoinLedgerRepository ledgerRepository;

    @Value("${app.loyalty.earn-per-rupees:100}")
    private BigDecimal earnPerRupees;

    @Value("${app.loyalty.coin-value-rupees:1}")
    private BigDecimal coinValueRupees;

    public int calculateEarnedCoins(BigDecimal productSubtotal) {
        if (productSubtotal == null || productSubtotal.compareTo(BigDecimal.ZERO) <= 0
                || earnPerRupees == null || earnPerRupees.compareTo(BigDecimal.ZERO) <= 0) {
            return 0;
        }
        return productSubtotal.divideToIntegralValue(earnPerRupees).intValue();
    }

    public BigDecimal calculateCoinDiscount(int coins) {
        if (coins <= 0 || coinValueRupees == null || coinValueRupees.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return coinValueRupees.multiply(BigDecimal.valueOf(coins)).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Validates and computes redemption under a row lock on the user (caller must hold the lock via
     * {@link UserRepository#findByIdForUpdate}). Returns the exact coins actually deducted.
     */
    @Transactional
    public int debitForOrder(User lockedUser, Order order, int requestedCoins, BigDecimal maxPayableBeforeCoins) {
        if (requestedCoins <= 0) return 0;
        if (lockedUser.getSafeCoinBalance() < requestedCoins) {
            throw new BadRequestException("Insufficient loyalty coins. Available: " + lockedUser.getSafeCoinBalance());
        }
        int maxCoinsByTotal = coinValueRupees.compareTo(BigDecimal.ZERO) > 0
                ? maxPayableBeforeCoins.divideToIntegralValue(coinValueRupees).intValue()
                : 0;
        // Leave at least INR 1.00 payable when redeeming so online checkout always meets provider minimum.
        int payableCap = Math.max(0, maxCoinsByTotal - 1);
        int actualCoins = Math.min(requestedCoins, payableCap);
        if (actualCoins <= 0) return 0;

        int newBalance = lockedUser.getSafeCoinBalance() - actualCoins;
        lockedUser.setCoinBalance(newBalance);
        userRepository.save(lockedUser);

        ledgerRepository.save(LoyaltyCoinLedger.builder()
                .user(lockedUser)
                .order(order)
                .orderNumber(order.getOrderNumber())
                .entryType(LoyaltyCoinLedger.EntryType.REDEEM)
                .coins(-actualCoins)
                .balanceAfter(newBalance)
                .description("Redeemed " + actualCoins + " coins on order " + order.getOrderNumber())
                .build());
        log.info("Debited {} coins from user {} for order {}", actualCoins, lockedUser.getId(), order.getOrderNumber());
        return actualCoins;
    }

    /** Credits earned coins exactly once when an order is marked DELIVERED. */
    @Transactional
    public void creditEarnedOnDelivery(Order order) {
        if (order == null || order.getId() == null) return;
        int coins = order.getSafeCoinsEarned();
        if (coins <= 0) return;
        if (ledgerRepository.existsByOrderIdAndEntryType(order.getId(), LoyaltyCoinLedger.EntryType.EARN)) {
            return;
        }
        User lockedUser = userRepository.findByIdForUpdate(order.getUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        int newBalance = lockedUser.getSafeCoinBalance() + coins;
        lockedUser.setCoinBalance(newBalance);
        userRepository.save(lockedUser);

        ledgerRepository.save(LoyaltyCoinLedger.builder()
                .user(lockedUser)
                .order(order)
                .orderNumber(order.getOrderNumber())
                .entryType(LoyaltyCoinLedger.EntryType.EARN)
                .coins(coins)
                .balanceAfter(newBalance)
                .description("Earned " + coins + " coins on delivered order " + order.getOrderNumber())
                .build());
        log.info("Credited {} coins to user {} for delivered order {}", coins, lockedUser.getId(), order.getOrderNumber());
    }

    /** Idempotently reverses earned and/or redeemed coins when an order is cancelled or refunded. */
    @Transactional
    public void reverseForOrder(Order order, String reason) {
        if (order == null || order.getId() == null) return;
        User lockedUser = userRepository.findByIdForUpdate(order.getUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        boolean wasRedeemed = ledgerRepository.existsByOrderIdAndEntryType(order.getId(), LoyaltyCoinLedger.EntryType.REDEEM);
        boolean redeemReversed = ledgerRepository.existsByOrderIdAndEntryType(order.getId(), LoyaltyCoinLedger.EntryType.REVERSAL_REDEEM);
        if (wasRedeemed && !redeemReversed && order.getSafeCoinsRedeemed() > 0) {
            int restore = order.getSafeCoinsRedeemed();
            int newBalance = lockedUser.getSafeCoinBalance() + restore;
            lockedUser.setCoinBalance(newBalance);
            userRepository.save(lockedUser);
            ledgerRepository.save(LoyaltyCoinLedger.builder()
                    .user(lockedUser)
                    .order(order)
                    .orderNumber(order.getOrderNumber())
                    .entryType(LoyaltyCoinLedger.EntryType.REVERSAL_REDEEM)
                    .coins(restore)
                    .balanceAfter(newBalance)
                    .description("Restored " + restore + " redeemed coins (" + reason + ") for order " + order.getOrderNumber())
                    .build());
        }

        boolean wasEarned = ledgerRepository.existsByOrderIdAndEntryType(order.getId(), LoyaltyCoinLedger.EntryType.EARN);
        boolean earnReversed = ledgerRepository.existsByOrderIdAndEntryType(order.getId(), LoyaltyCoinLedger.EntryType.REVERSAL_EARN);
        if (wasEarned && !earnReversed && order.getSafeCoinsEarned() > 0) {
            int deduct = order.getSafeCoinsEarned();
            int newBalance = lockedUser.getSafeCoinBalance() - deduct;
            lockedUser.setCoinBalance(newBalance);
            userRepository.save(lockedUser);
            ledgerRepository.save(LoyaltyCoinLedger.builder()
                    .user(lockedUser)
                    .order(order)
                    .orderNumber(order.getOrderNumber())
                    .entryType(LoyaltyCoinLedger.EntryType.REVERSAL_EARN)
                    .coins(-deduct)
                    .balanceAfter(newBalance)
                    .description("Reversed " + deduct + " earned coins (" + reason + ") for order " + order.getOrderNumber())
                    .build());
        }
    }

    public LoyaltySummaryDTO getCustomerSummary(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        long orderCount = orderRepository.findByUserIdOrderByCreatedAtDesc(userId).size();
        List<LoyaltySummaryDTO.LedgerEntryDTO> entries = ledgerRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(e -> LoyaltySummaryDTO.LedgerEntryDTO.builder()
                        .id(e.getId())
                        .orderId(e.getOrder() != null ? e.getOrder().getId() : null)
                        .orderNumber(e.getOrderNumber())
                        .entryType(e.getEntryType().name())
                        .coins(e.getCoins())
                        .balanceAfter(e.getBalanceAfter())
                        .description(e.getDescription())
                        .createdAt(e.getCreatedAt())
                        .build())
                .toList();

        return LoyaltySummaryDTO.builder()
                .coinBalance(user.getSafeCoinBalance())
                .orderCount(orderCount)
                .earnPerRupees(earnPerRupees)
                .coinValueRupees(coinValueRupees)
                .ledger(entries)
                .build();
    }
}

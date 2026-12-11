package com.ngo.impact.service;

import com.ngo.impact.dto.AdminAnalyticsDTO;
import com.ngo.impact.dto.AuditLogDTO;
import com.ngo.impact.dto.OrderDTO;
import com.ngo.impact.dto.ProductDTO;
import com.ngo.impact.entity.AuditLog;
import com.ngo.impact.entity.Campaign;
import com.ngo.impact.entity.ImpactProject;
import com.ngo.impact.entity.Order;
import com.ngo.impact.entity.Product;
import com.ngo.impact.entity.User;
import com.ngo.impact.repository.*;
import com.ngo.impact.security.RolePermissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/** Dashboard figures, all computed from stored records. */
@Service
@RequiredArgsConstructor
public class AdminAnalyticsService {

    static final int LOW_STOCK_THRESHOLD = 10;

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final CampaignRepository campaignRepository;
    private final ImpactProjectRepository impactProjectRepository;
    private final ImpactStoryRepository impactStoryRepository;
    private final ContactMessageRepository contactMessageRepository;
    private final AuditLogRepository auditLogRepository;
    private final OrderService orderService;
    private final ProductService productService;
    private final ImpactService impactService;

    @Transactional(readOnly = true)
    public AdminAnalyticsDTO getAnalyticsOverview() {
        return getAnalyticsOverview(null, null);
    }

    @Transactional(readOnly = true)
    public AdminAnalyticsDTO getAnalyticsOverview(LocalDate from, LocalDate to) {
        BigDecimal totalRevenue = orderRepository.sumTotalRevenue();
        if (totalRevenue == null) totalRevenue = BigDecimal.ZERO;

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime monthStart = YearMonth.from(now).atDay(1).atStartOfDay();
        BigDecimal monthlyRevenue = orderRepository.sumRevenueBetween(monthStart, now);
        if (monthlyRevenue == null) monthlyRevenue = BigDecimal.ZERO;

        // Archived (INACTIVE) products are not for sale, so they don't raise stock alerts.
        long lowStockCount = productRepository.countByStockQuantityLessThanAndStatusNot(LOW_STOCK_THRESHOLD, Product.Status.INACTIVE);
        List<ProductDTO> lowStockProducts = productRepository
                .findByStockQuantityLessThanAndStatusNotOrderByStockQuantityAsc(LOW_STOCK_THRESHOLD, Product.Status.INACTIVE, PageRequest.of(0, 6))
                .stream().map(productService::mapToDTO).collect(Collectors.toList());

        List<OrderDTO> recentOrders = orderRepository.findAll(PageRequest.of(0, 6, Sort.by("createdAt").descending()))
                .stream().map(orderService::mapToDTO).collect(Collectors.toList());

        Map<String, Long> ordersByStatus = new LinkedHashMap<>();
        for (Order.OrderStatus s : Order.OrderStatus.values()) {
            ordersByStatus.put(s.name(), orderRepository.countByOrderStatus(s));
        }

        long refundsDue = orderRepository.countByPaymentStatusAndOrderStatus(
                Order.PaymentStatus.PAID, Order.OrderStatus.CANCELLED);

        LocalDate effectiveFrom = from != null ? from : LocalDate.now().minusMonths(5).withDayOfMonth(1);
        LocalDate effectiveTo = to != null ? to : LocalDate.now();
        List<Order> rangeOrders = orderRepository.findBetween(
                effectiveFrom.atStartOfDay(), effectiveTo.atTime(23, 59, 59));

        List<AdminAnalyticsDTO.TrendPoint> revenueTrend = buildMonthlyTrend(effectiveFrom, effectiveTo, rangeOrders);

        List<AdminAnalyticsDTO.ProductPerformance> topProducts = orderItemRepository
                .findTopSellingProducts(PageRequest.of(0, 6)).stream()
                .map(row -> AdminAnalyticsDTO.ProductPerformance.builder()
                        .productId(((Number) row[0]).longValue())
                        .productName((String) row[1])
                        .sku((String) row[2])
                        .unitsSold(((Number) row[3]).longValue())
                        .revenue((BigDecimal) row[4])
                        .build())
                .collect(Collectors.toList());

        List<AuditLogDTO> recentAuditLogs = auditLogRepository
                .findAll(PageRequest.of(0, 8, Sort.by(Sort.Direction.DESC, "createdAt")))
                .stream().map(AdminAnalyticsService::mapAudit).collect(Collectors.toList());

        return AdminAnalyticsDTO.builder()
                .totalRevenue(totalRevenue)
                .monthlyRevenue(monthlyRevenue)
                .totalOrders(orderRepository.count())
                .paidOrders(orderRepository.countByPaymentStatus(Order.PaymentStatus.PAID))
                .pendingPaymentOrders(orderRepository.countByPaymentStatus(Order.PaymentStatus.PENDING)
                        + orderRepository.countByPaymentStatus(Order.PaymentStatus.FAILED))
                .refundsDueCount(refundsDue)
                .ordersByStatus(ordersByStatus)
                .totalCustomers(userRepository.countByRole(User.Role.CUSTOMER))
                .totalAdministrators(userRepository.countByRoleIn(RolePermissionService.ADMIN_PORTAL_ROLES))
                .totalProducts(productRepository.count())
                .activeProducts(productRepository.countByStatus(Product.Status.ACTIVE))
                .outOfStockProducts(productRepository.countByStatus(Product.Status.OUT_OF_STOCK))
                .lowStockProductsCount(lowStockCount)
                .lowStockThreshold(LOW_STOCK_THRESHOLD)
                .totalCampaigns(campaignRepository.count())
                .activeCampaignsCount(campaignRepository.countByStatus(Campaign.Status.ACTIVE))
                .totalImpactProjects(impactProjectRepository.count())
                .activeImpactProjects(impactProjectRepository.countByStatus(ImpactProject.Status.ACTIVE))
                .publishedStoriesCount(impactStoryRepository.countByPublishedTrue())
                .newContactMessages(impactService.countNewContactMessages())
                .totalContactMessages(contactMessageRepository.count())
                .recentOrders(recentOrders)
                .lowStockProducts(lowStockProducts)
                .revenueTrend(revenueTrend)
                .topProducts(topProducts)
                .campaignPerformance(impactService.getAllCampaigns())
                .impactMetrics(impactService.getAllMetrics())
                .recentAuditLogs(recentAuditLogs)
                .build();
    }

    private List<AdminAnalyticsDTO.TrendPoint> buildMonthlyTrend(LocalDate from, LocalDate to, List<Order> orders) {
        YearMonth startYm = YearMonth.from(from);
        YearMonth endYm = YearMonth.from(to);
        if (endYm.isBefore(startYm)) {
            YearMonth tmp = startYm;
            startYm = endYm;
            endYm = tmp;
        }
        Map<YearMonth, BigDecimal> revByMonth = new LinkedHashMap<>();
        Map<YearMonth, Long> countByMonth = new LinkedHashMap<>();
        YearMonth cursor = startYm;
        while (!cursor.isAfter(endYm)) {
            revByMonth.put(cursor, BigDecimal.ZERO);
            countByMonth.put(cursor, 0L);
            cursor = cursor.plusMonths(1);
        }

        for (Order o : orders) {
            if (o.getCreatedAt() == null) continue;
            YearMonth ym = YearMonth.from(o.getCreatedAt());
            if (!countByMonth.containsKey(ym)) continue;
            countByMonth.put(ym, countByMonth.get(ym) + 1);
            if (o.getPaymentStatus() == Order.PaymentStatus.PAID && o.getOrderStatus() != Order.OrderStatus.CANCELLED) {
                revByMonth.put(ym, revByMonth.get(ym).add(o.getTotalAmount()));
            }
        }

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MMM yyyy");
        List<AdminAnalyticsDTO.TrendPoint> points = new ArrayList<>();
        for (YearMonth ym : countByMonth.keySet()) {
            points.add(AdminAnalyticsDTO.TrendPoint.builder()
                    .label(ym.format(fmt))
                    .revenue(revByMonth.get(ym))
                    .orders(countByMonth.get(ym))
                    .build());
        }
        return points;
    }

    public static AuditLogDTO mapAudit(AuditLog log) {
        return AuditLogDTO.builder()
                .id(log.getId())
                .actorUserId(log.getActorUserId())
                .actorEmail(log.getActorEmail())
                .actorRole(log.getActorRole())
                .action(log.getAction())
                .entityType(log.getEntityType())
                .entityId(log.getEntityId())
                .details(log.getDetails())
                .result(log.getResult().name())
                .ipAddress(log.getIpAddress())
                .createdAt(log.getCreatedAt())
                .build();
    }
}

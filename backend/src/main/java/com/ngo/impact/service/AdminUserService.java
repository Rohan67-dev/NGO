package com.ngo.impact.service;

import com.ngo.impact.dto.*;
import com.ngo.impact.entity.Order;
import com.ngo.impact.entity.User;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.exception.ForbiddenException;
import com.ngo.impact.exception.ResourceNotFoundException;
import com.ngo.impact.repository.AddressRepository;
import com.ngo.impact.repository.OrderRepository;
import com.ngo.impact.repository.UserRepository;
import com.ngo.impact.security.RolePermissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final AddressRepository addressRepository;
    private final OrderService orderService;
    private final AuthService authService;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;
    private final RolePermissionService rolePermissionService;

    @Transactional(readOnly = true)
    public Page<UserDTO> listUsers(String roleStr, Boolean active, String query, int page, int size) {
        User.Role role = StringUtils.hasText(roleStr) ? parseRole(roleStr) : null;
        return userRepository.searchAdmin(
                role,
                active,
                StringUtils.hasText(query) ? query.trim() : null,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)), Sort.by(Sort.Direction.DESC, "createdAt"))
        ).map(authService::mapToUserDTO);
    }

    @Transactional(readOnly = true)
    public AdminUserDetailDTO getUserDetail(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        List<Order> userOrders = orderRepository.findByUserIdOrderByCreatedAtDesc(userId);
        BigDecimal spent = userOrders.stream()
                .filter(o -> o.getPaymentStatus() == Order.PaymentStatus.PAID && o.getOrderStatus() != Order.OrderStatus.CANCELLED)
                .map(Order::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return AdminUserDetailDTO.builder()
                .user(authService.mapToUserDTO(user))
                .lastLoginAt(user.getLastLoginAt())
                .orderCount((long) userOrders.size())
                .totalSpent(spent)
                .addressCount(addressRepository.findByUserId(userId).size())
                .orders(userOrders.stream().limit(25).map(orderService::mapToDTO).collect(Collectors.toList()))
                .build();
    }

    @Transactional
    public UserDTO createStaffUser(CreateStaffRequest request, Long actorId) {
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            throw new BadRequestException("An account with this email already exists");
        }
        User.Role role = parseRole(request.getRole());
        User created = userRepository.save(User.builder()
                .firstName(request.getFirstName().trim())
                .lastName(request.getLastName().trim())
                .email(email)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .phone(StringUtils.hasText(request.getPhone()) ? request.getPhone().trim() : null)
                .role(role)
                .active(true)
                .build());

        auditLogService.logCurrentActor("ADMIN_USER_CREATED", "USER", String.valueOf(created.getId()),
                "Created account " + created.getEmail() + " with role " + role.name() + " (by actor #" + actorId + ")");
        return authService.mapToUserDTO(created);
    }

    @Transactional
    public UserDTO updateRole(Long targetUserId, String roleStr, Long actorId) {
        if (targetUserId.equals(actorId)) {
            throw new BadRequestException("You cannot modify your own role");
        }
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        User.Role newRole = parseRole(roleStr);
        User.Role previous = target.getRole();
        target.setRole(newRole);
        target.incrementTokenVersion();
        User saved = userRepository.save(target);

        auditLogService.logCurrentActor("USER_ROLE_CHANGED", "USER", String.valueOf(saved.getId()),
                "Changed " + saved.getEmail() + " role from " + previous + " to " + newRole);
        return authService.mapToUserDTO(saved);
    }

    @Transactional
    public UserDTO updateStatus(Long targetUserId, boolean active, Long actorId, User.Role actorRole) {
        if (targetUserId.equals(actorId)) {
            throw new BadRequestException("You cannot deactivate your own account");
        }
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (actorRole != User.Role.SUPER_ADMIN && rolePermissionService.isAdminPortalRole(target.getRole())) {
            throw new ForbiddenException("Only Super Admin can activate or deactivate administrator/staff accounts");
        }

        target.setActive(active);
        if (!active) {
            target.incrementTokenVersion();
        }
        User saved = userRepository.save(target);

        auditLogService.logCurrentActor(active ? "USER_ACTIVATED" : "USER_DEACTIVATED",
                "USER", String.valueOf(saved.getId()),
                (active ? "Activated " : "Deactivated ") + saved.getEmail() + " (" + saved.getRole() + ")");
        return authService.mapToUserDTO(saved);
    }

    private static User.Role parseRole(String roleStr) {
        try {
            return User.Role.valueOf(roleStr.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BadRequestException("Invalid role: " + roleStr);
        }
    }
}

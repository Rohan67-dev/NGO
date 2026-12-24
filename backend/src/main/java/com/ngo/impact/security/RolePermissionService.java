package com.ngo.impact.security;

import com.ngo.impact.entity.User;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Central RBAC permission map matching backend @PreAuthorize rules and admin portal navigation.
 */
@Service
public class RolePermissionService {

    public static final Set<User.Role> ADMIN_PORTAL_ROLES = EnumSet.of(
            User.Role.SUPER_ADMIN,
            User.Role.ADMIN,
            User.Role.STAFF,
            User.Role.INVENTORY_MANAGER,
            User.Role.DISPATCHER
    );

    private static final Map<User.Role, List<String>> ROLE_PERMISSIONS = new EnumMap<>(User.Role.class);

    static {
        ROLE_PERMISSIONS.put(User.Role.SUPER_ADMIN, List.of(
                "DASHBOARD_VIEW", "PRODUCTS_READ", "PRODUCTS_WRITE", "CATEGORIES_READ", "CATEGORIES_WRITE",
                "INVENTORY_MANAGE", "ORDERS_READ", "ORDERS_WRITE", "DISPATCH_MANAGE", "PAYMENTS_READ",
                "USERS_READ", "USERS_WRITE", "ROLES_MANAGE", "CAMPAIGNS_MANAGE", "IMPACT_MANAGE",
                "STORIES_MANAGE", "ANNOUNCEMENTS_MANAGE", "MESSAGES_MANAGE", "NOTIFICATIONS_VIEW",
                "REPORTS_EXPORT", "PURCHASE_REPORTS", "BULK_DATA_MANAGE", "AUDIT_READ", "SETTINGS_MANAGE",
                "OPERATIONS_VIEW", "OPERATIONS_MANAGE", "OPERATIONS_CONFIDENTIAL"
        ));
        ROLE_PERMISSIONS.put(User.Role.ADMIN, List.of(
                "DASHBOARD_VIEW", "PRODUCTS_READ", "PRODUCTS_WRITE", "CATEGORIES_READ", "CATEGORIES_WRITE",
                "INVENTORY_MANAGE", "ORDERS_READ", "ORDERS_WRITE", "DISPATCH_MANAGE", "PAYMENTS_READ",
                "USERS_READ", "USERS_WRITE", "CAMPAIGNS_MANAGE", "IMPACT_MANAGE",
                "STORIES_MANAGE", "ANNOUNCEMENTS_MANAGE", "MESSAGES_MANAGE", "NOTIFICATIONS_VIEW",
                "REPORTS_EXPORT", "PURCHASE_REPORTS", "BULK_DATA_MANAGE", "OPERATIONS_VIEW", "OPERATIONS_MANAGE"
        ));
        ROLE_PERMISSIONS.put(User.Role.STAFF, List.of(
                "DASHBOARD_VIEW", "PRODUCTS_READ", "CATEGORIES_READ", "ORDERS_READ", "PAYMENTS_READ",
                "CAMPAIGNS_MANAGE", "IMPACT_MANAGE", "STORIES_MANAGE", "ANNOUNCEMENTS_MANAGE",
                "MESSAGES_MANAGE", "NOTIFICATIONS_VIEW", "BULK_DATA_MANAGE", "OPERATIONS_VIEW", "OPERATIONS_MANAGE"
        ));
        ROLE_PERMISSIONS.put(User.Role.INVENTORY_MANAGER, List.of(
                "DASHBOARD_VIEW", "PRODUCTS_READ", "PRODUCTS_WRITE", "CATEGORIES_READ", "CATEGORIES_WRITE",
                "INVENTORY_MANAGE", "NOTIFICATIONS_VIEW", "REPORTS_EXPORT", "BULK_DATA_MANAGE", "OPERATIONS_VIEW"
        ));
        ROLE_PERMISSIONS.put(User.Role.DISPATCHER, List.of(
                "DASHBOARD_VIEW", "ORDERS_READ", "DISPATCH_MANAGE", "PAYMENTS_READ", "NOTIFICATIONS_VIEW",
                "OPERATIONS_VIEW"
        ));
        ROLE_PERMISSIONS.put(User.Role.CUSTOMER, List.of());
    }

    public boolean isAdminPortalRole(User.Role role) {
        return role != null && ADMIN_PORTAL_ROLES.contains(role);
    }

    public List<String> getPermissions(User.Role role) {
        if (role == null) return List.of();
        return ROLE_PERMISSIONS.getOrDefault(role, List.of());
    }
}

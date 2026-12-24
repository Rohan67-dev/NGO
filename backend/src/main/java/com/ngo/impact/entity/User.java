package com.ngo.impact.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "users", indexes = {
    @Index(name = "idx_user_email", columnList = "email"),
    @Index(name = "idx_user_role", columnList = "role")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String firstName;

    @Column(nullable = false)
    private String lastName;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Builder.Default
    @Column(nullable = false)
    private Boolean active = true;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    private LocalDateTime lastLoginAt;

    @Builder.Default
    @Column(nullable = false)
    private Integer coinBalance = 0;

    public int getSafeCoinBalance() {
        return coinBalance != null ? coinBalance : 0;
    }

    /** Incremented on logout, password change, or deactivation to invalidate previously issued JWTs. */
    @Builder.Default
    private Integer tokenVersion = 0;

    public int getSafeTokenVersion() {
        return tokenVersion != null ? tokenVersion : 0;
    }

    public void incrementTokenVersion() {
        this.tokenVersion = getSafeTokenVersion() + 1;
    }

    public enum Role {
        CUSTOMER, ADMIN, SUPER_ADMIN, STAFF, INVENTORY_MANAGER, DISPATCHER
    }
}

package com.ngo.impact.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminUserDetailDTO {
    private UserDTO user;
    private LocalDateTime lastLoginAt;
    private Long orderCount;
    private BigDecimal totalSpent;
    private Integer addressCount;
    private List<OrderDTO> orders;
}

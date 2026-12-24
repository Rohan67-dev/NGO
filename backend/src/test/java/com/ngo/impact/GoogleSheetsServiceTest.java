package com.ngo.impact;

import com.ngo.impact.entity.Order;
import com.ngo.impact.entity.OrderItem;
import com.ngo.impact.entity.User;
import com.ngo.impact.service.GoogleSheetsService;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GoogleSheetsServiceTest {

    @Test
    void parsesAppendedRowNumberFromUpdatedRange() {
        JSONObject resp = new JSONObject().put("updates", new JSONObject().put("updatedRange", "Orders!A14:H14"));
        assertThat(GoogleSheetsService.parseAppendedRowNumber(resp)).isEqualTo(14);
    }

    @Test
    void buildsExpectedEightColumnRowAndDisplayStage() {
        User u = User.builder().firstName("Asha").lastName("Devi").email("asha@example.com").build();
        Order o = Order.builder()
                .orderNumber("ORD-123")
                .user(u)
                .totalAmount(new BigDecimal("599.00"))
                .orderStatus(Order.OrderStatus.PROCESSING)
                .assignedToUserId(2L)
                .assignedToName("Rohan")
                .assignedToEmail("rohan@ngo.org")
                .estimatedDeliveryDays(3)
                .estimatedDeliveryDate(LocalDate.of(2026, 12, 27))
                .createdAt(LocalDateTime.of(2026, 12, 24, 10, 0))
                .items(List.of(OrderItem.builder().productName("Warli Tote").quantity(2).build()))
                .build();

        GoogleSheetsService svc = new GoogleSheetsService(null);
        List<Object> row = svc.buildRowValues(o);
        assertThat(row).hasSize(8);
        assertThat(row.get(0)).isEqualTo("ORD-123");
        assertThat(row.get(2)).isEqualTo("Asha Devi (asha@example.com)");
        assertThat(row.get(3)).isEqualTo("Warli Tote x2");
        assertThat(row.get(4)).isEqualTo("INR 599.00");
        assertThat(row.get(5)).isEqualTo("Rohan (rohan@ngo.org)");
        assertThat(row.get(6)).isEqualTo("ASSIGNED");
        assertThat(row.get(7)).isEqualTo("2026-12-27 (3d)");
    }
}

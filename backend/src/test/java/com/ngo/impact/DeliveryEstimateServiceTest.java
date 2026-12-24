package com.ngo.impact;

import com.ngo.impact.dto.AddressDTO;
import com.ngo.impact.dto.DeliveryEstimateDTO;
import com.ngo.impact.service.DeliveryEstimateService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class DeliveryEstimateServiceTest {

    private final DeliveryEstimateService service = new DeliveryEstimateService("Pune", "Maharashtra", "India");
    private final LocalDate base = LocalDate.of(2026, 12, 24);

    @Test
    void sameDistrictIs2Days() {
        AddressDTO addr = AddressDTO.builder()
                .district("  pune ")
                .city("Pimpri")
                .state("Maharashtra")
                .country("India")
                .build();
        DeliveryEstimateDTO est = service.estimate(addr, base);
        assertThat(est.getZone()).isEqualTo(DeliveryEstimateService.ZONE_SAME_DISTRICT);
        assertThat(est.getEstimatedDays()).isEqualTo(2);
        assertThat(est.getEstimatedDate()).isEqualTo(base.plusDays(2));
    }

    @Test
    void fallsBackToCityWhenDistrictMissing() {
        AddressDTO addr = AddressDTO.builder()
                .city("Pune")
                .state("maharashtra")
                .country("india")
                .build();
        DeliveryEstimateDTO est = service.estimate(addr, base);
        assertThat(est.getZone()).isEqualTo(DeliveryEstimateService.ZONE_SAME_DISTRICT);
        assertThat(est.getEstimatedDays()).isEqualTo(2);
    }

    @Test
    void sameStateDifferentDistrictIs3Days() {
        AddressDTO addr = AddressDTO.builder()
                .district("Mumbai")
                .city("Mumbai")
                .state("Maharashtra")
                .country("India")
                .build();
        DeliveryEstimateDTO est = service.estimate(addr, base);
        assertThat(est.getZone()).isEqualTo(DeliveryEstimateService.ZONE_SAME_STATE);
        assertThat(est.getEstimatedDays()).isEqualTo(3);
        assertThat(est.getEstimatedDate()).isEqualTo(base.plusDays(3));
    }

    @Test
    void otherStateInIndiaIs7Days() {
        AddressDTO addr = AddressDTO.builder()
                .district("Jaipur")
                .city("Jaipur")
                .state("Rajasthan")
                .country("India")
                .build();
        DeliveryEstimateDTO est = service.estimate(addr, base);
        assertThat(est.getZone()).isEqualTo(DeliveryEstimateService.ZONE_OTHER_STATE);
        assertThat(est.getEstimatedDays()).isEqualTo(7);
        assertThat(est.getEstimatedDate()).isEqualTo(base.plusDays(7));
    }

    @Test
    void internationalIs15Days() {
        AddressDTO addr = AddressDTO.builder()
                .city("London")
                .state("Greater London")
                .country("United Kingdom")
                .build();
        DeliveryEstimateDTO est = service.estimate(addr, base);
        assertThat(est.getZone()).isEqualTo(DeliveryEstimateService.ZONE_INTERNATIONAL);
        assertThat(est.getEstimatedDays()).isEqualTo(15);
        assertThat(est.getEstimatedDate()).isEqualTo(base.plusDays(15));
    }
}

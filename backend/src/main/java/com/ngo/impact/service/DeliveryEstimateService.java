package com.ngo.impact.service;

import com.ngo.impact.dto.AddressDTO;
import com.ngo.impact.dto.DeliveryEstimateDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.Locale;

/**
 * Computes server-side delivery zone and estimated arrival date based on configurable store location.
 */
@Service
public class DeliveryEstimateService {

    public static final String ZONE_SAME_DISTRICT = "SAME_DISTRICT";
    public static final String ZONE_SAME_STATE = "SAME_STATE";
    public static final String ZONE_OTHER_STATE = "OTHER_STATE";
    public static final String ZONE_INTERNATIONAL = "INTERNATIONAL";

    private final String storeDistrict;
    private final String storeState;
    private final String storeCountry;

    public DeliveryEstimateService(
            @Value("${app.store.district:New Delhi}") String storeDistrict,
            @Value("${app.store.state:Delhi}") String storeState,
            @Value("${app.store.country:India}") String storeCountry) {
        this.storeDistrict = normalize(storeDistrict);
        this.storeState = normalize(storeState);
        this.storeCountry = normalize(storeCountry);
    }

    public DeliveryEstimateDTO estimate(AddressDTO address) {
        return estimate(address, LocalDate.now());
    }

    public DeliveryEstimateDTO estimate(AddressDTO address, LocalDate baseDate) {
        String country = normalize(address != null ? address.getCountry() : null);
        String state = normalize(address != null ? address.getState() : null);
        String district = normalize(address != null && StringUtils.hasText(address.getDistrict())
                ? address.getDistrict()
                : (address != null ? address.getCity() : null));

        if (!StringUtils.hasText(country) || !country.equals(storeCountry)) {
            return build(ZONE_INTERNATIONAL, "International / Air Shipping", 15, baseDate);
        }
        if (StringUtils.hasText(state) && state.equals(storeState)) {
            if (StringUtils.hasText(district) && district.equals(storeDistrict)) {
                return build(ZONE_SAME_DISTRICT, "Same District Express", 2, baseDate);
            }
            return build(ZONE_SAME_STATE, "Same State Delivery", 3, baseDate);
        }
        return build(ZONE_OTHER_STATE, "All India Standard Delivery", 7, baseDate);
    }

    private static DeliveryEstimateDTO build(String zone, String label, int days, LocalDate baseDate) {
        return DeliveryEstimateDTO.builder()
                .zone(zone)
                .label(label)
                .estimatedDays(days)
                .estimatedDate(baseDate.plusDays(days))
                .build();
    }

    private static String normalize(String value) {
        if (!StringUtils.hasText(value)) return "";
        return value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}

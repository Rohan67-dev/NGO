package com.ngo.impact.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateOrderRequest {
    @NotNull(message = "Shipping address is required")
    @Valid
    private AddressDTO shippingAddress;

    /** When true the shipping address is stored in the customer's address book (if not already there). */
    private Boolean saveAddress;

    /** F6: Optional gift wrap / note option. Fee is always calculated server-side. */
    private Boolean isGift;

    @Size(max = 300, message = "Gift message must be 300 characters or fewer")
    private String giftMessage;

    /** F5: Optional loyalty coins to redeem on this order. Validated and deducted server-side. */
    private Integer coinsToRedeem;
}

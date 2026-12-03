package com.abs.app.application.order.dto;

import com.abs.app.common.constant.OrderConstant;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CheckoutRequestDto {
    @NotNull(message = OrderConstant.ADDRESS_NOT_NULL)
    private Long addressId;

    @Size(max = 100, message = OrderConstant.IDEMPOTENCY_KEY_TOO_LONG)
    private String idempotencyKey;
}

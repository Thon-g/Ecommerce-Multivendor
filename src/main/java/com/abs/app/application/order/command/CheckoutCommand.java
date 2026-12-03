package com.abs.app.application.order.command;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class CheckoutCommand {
    private String userId;
    private Long addressId;
    private String idempotencyKey;

    public CheckoutCommand(String userId, Long addressId) {
        this(userId, addressId, null);
    }
}

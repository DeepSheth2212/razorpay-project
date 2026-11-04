package com.deepsheth.razorpay.payment_service.dto.request;

import com.deepsheth.razorpay.common_lib.entity.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.Map;

public record CreateOrderRequest(
        @NotNull(message = "Amount is required!")
        Money amount,

        @Size(max = 100)
        String receipt, //this will be the actual orderId created at merchant's backend

        Map<String, Object> notes, //in this merchant can provide some info to be saved in our db

        LocalDateTime expiresAt,

        @Valid
        CustomerDetails customer
) {
    public record CustomerDetails(
            @Size(max = 200)
            String name,

            @Email
            @Size(max = 200)
            String email,

            @Size(max = 20)
            String phone
    ) {
    }
}

package com.deepsheth.razorpay.vault_service.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

@Target({ ElementType.FIELD, ElementType.PARAMETER })
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Constraint(validatedBy = {ExpiryYearValidator.class})
public @interface ExpiryYear {
    String message() default "Invalid expiry year";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}

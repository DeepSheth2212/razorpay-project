package com.deepsheth.razorpay.common_lib.dto;

public sealed interface PaymentProcessorResponse permits PaymentProcessorResponse.Pending, PaymentProcessorResponse.Success, PaymentProcessorResponse.Failure{
    record Pending(String processorRef) implements PaymentProcessorResponse{}
    record Success(String processorRef, String bankRef) implements PaymentProcessorResponse{}
    record Failure(String errorCode, String errorDescription) implements PaymentProcessorResponse{}
}

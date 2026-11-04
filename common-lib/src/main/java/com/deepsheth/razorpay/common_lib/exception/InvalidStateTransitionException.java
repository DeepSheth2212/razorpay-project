package com.deepsheth.razorpay.common_lib.exception;

public class InvalidStateTransitionException extends RuntimeException {

    public InvalidStateTransitionException(String fromState, String event) {
        super("Invalid state transition from: " + fromState + " with event: " + event);
    }
}

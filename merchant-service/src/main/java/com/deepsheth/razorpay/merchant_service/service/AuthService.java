package com.deepsheth.razorpay.merchant_service.service;

import com.deepsheth.razorpay.merchant_service.dto.request.LoginRequest;
import com.deepsheth.razorpay.merchant_service.dto.request.MerchantSignupRequest;
import com.deepsheth.razorpay.merchant_service.dto.response.LoginResponse;
import com.deepsheth.razorpay.merchant_service.dto.response.MerchantResponse;

public interface AuthService {
    MerchantResponse signup(MerchantSignupRequest request);

    LoginResponse login(LoginRequest request);
}

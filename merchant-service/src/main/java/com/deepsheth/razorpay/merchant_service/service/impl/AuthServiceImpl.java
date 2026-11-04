package com.deepsheth.razorpay.merchant_service.service.impl;

import com.deepsheth.razorpay.common_lib.enums.MerchantStatus;
import com.deepsheth.razorpay.common_lib.enums.UserRole;
import com.deepsheth.razorpay.common_lib.exception.DuplicateResourceException;
import com.deepsheth.razorpay.common_lib.exception.ResourceNotFoundException;
import com.deepsheth.razorpay.merchant_service.dto.request.LoginRequest;
import com.deepsheth.razorpay.merchant_service.dto.request.MerchantSignupRequest;
import com.deepsheth.razorpay.merchant_service.dto.response.LoginResponse;
import com.deepsheth.razorpay.merchant_service.dto.response.MerchantResponse;
import com.deepsheth.razorpay.merchant_service.entity.AppUser;
import com.deepsheth.razorpay.merchant_service.entity.Merchant;
import com.deepsheth.razorpay.merchant_service.mapper.MerchantMapper;
import com.deepsheth.razorpay.merchant_service.repository.AppUserRepository;
import com.deepsheth.razorpay.merchant_service.repository.MerchantRepository;
import com.deepsheth.razorpay.merchant_service.security.JwtUtil;
import com.deepsheth.razorpay.merchant_service.service.AuthService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class AuthServiceImpl implements AuthService {

    private final AppUserRepository appUserRepository;
    private final MerchantRepository merchantRepository;
    private final MerchantMapper merchantMapper;
    private final JwtUtil jwtUtil;
    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public MerchantResponse signup(MerchantSignupRequest request) {
        if (merchantRepository.existsByEmail(request.email())) {
            throw new DuplicateResourceException("DUPLICATE_MERCHANT", "Merchant with email " + request.email() + " already exists");
        }

        Merchant merchant = merchantMapper.toEntityFromSignupRequest(request);
        merchant.setMerchantStatus(MerchantStatus.PENDING_KYC);
        merchant = merchantRepository.save(merchant);

        AppUser user = AppUser.builder()
                .email(request.email())
                .passwordHash(passwordEncoder.encode(request.password()))
                .merchant(merchant)
                .role(UserRole.OWNER)
                .build();
        user = appUserRepository.save(user);

        return merchantMapper.toResponse(merchant);
    }

    @Override
    public LoginResponse login(LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email(), request.password())
        );
        AppUser appUser = appUserRepository.findByEmail(request.email())
                .orElseThrow(() -> new ResourceNotFoundException("User", request.email()));
        String token = jwtUtil.generateAccessToken(request.email(), appUser.getMerchant().getId(), appUser.getRole().name());
        return new LoginResponse(token);
    }
}

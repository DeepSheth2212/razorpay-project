package com.deepsheth.razorpay.merchant_service.security;

import com.deepsheth.razorpay.common_lib.exception.RateLimitException;
import com.deepsheth.razorpay.common_lib.ratelimit.RateLimitResult;
import com.deepsheth.razorpay.common_lib.ratelimit.RateLimiter;
import com.deepsheth.razorpay.merchant_service.cache.ApiKeyCache;
import com.deepsheth.razorpay.merchant_service.cache.ApiKeyCacheEntry;
import com.deepsheth.razorpay.merchant_service.entity.ApiKey;
import com.deepsheth.razorpay.merchant_service.repository.ApiKeyRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    private static final String BASIC_PREFIX = "Basic ";
    private final ApiKeyRepository apiKeyRepository;
    private final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder(); //we did this to avoid circular dependency because Password Encode bean is registerd in WebConfig and webconfig itself injects APIkeyauthfilter
    private final MerchantContext merchantContext;
    private final HandlerExceptionResolver handlerExceptionResolver;
    private final ApiKeyCache apiKeyCache;
    private final RateLimiter rateLimiter;

    @Value("${app.rate-limit.use-case.api-key.requests-per-minute:60}")
    private Integer requestsPerMinute;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {

        log.info("Incoming request: {}", request.getRequestURI());

        try {
            String authorizationHeader = request.getHeader("Authorization");
            if (authorizationHeader == null || !authorizationHeader.startsWith("Basic ")) {
                filterChain.doFilter(request, response);
                return;
            }

            String[] credentials = decode(authorizationHeader);
            if (credentials == null || credentials.length != 2) {
                throw new BadCredentialsException("Malformed API key authentication header");
            }

            String keyId = credentials[0];
            String rawSecret = credentials[1];

            ApiKeyCacheEntry apiKeyCacheEntry = apiKeyCache.get(keyId).orElseGet(() -> loadAndCache(keyId));
            if (apiKeyCacheEntry == null || !apiKeyCacheEntry.enabled() || !secretMatcher(rawSecret, apiKeyCacheEntry)) {
                throw new BadCredentialsException("Invalid API key authentication header");
            }

            RateLimitResult rateLimitResult = rateLimiter.check("apiKey:" + keyId, requestsPerMinute, 60);

            if (!rateLimitResult.isAllowed()) {
                log.warn("Too many request by keyId: {}", keyId);
                throw new RateLimitException("Too many request by keyId: " + keyId, rateLimitResult.retryAfterSeconds());
            }

            response.setHeader("X-RateLimit-Limit", String.valueOf(requestsPerMinute));
            response.setHeader("X-RateLimit-Remaining", String.valueOf(rateLimitResult.remaining()));

            var auth = new UsernamePasswordAuthenticationToken(keyId, null, List.of(new SimpleGrantedAuthority("API_KEY_ROLE")));

            SecurityContextHolder.getContext().setAuthentication(auth);
            merchantContext.setMerchantId(apiKeyCacheEntry.merchantId());
            merchantContext.setKeyId(apiKeyCacheEntry.keyId());

            filterChain.doFilter(request, response);

        } catch (Exception e) {
            handlerExceptionResolver.resolveException(request, response, null, e);
        }
    }

    private ApiKeyCacheEntry loadAndCache(String keyId) {
        ApiKey apiKey = apiKeyRepository.findByKeyId(keyId).orElse(null);
        if (apiKey == null) return null;
        ApiKeyCacheEntry apiKeyCacheEntry = new ApiKeyCacheEntry(
                apiKey.getKeyId(),
                apiKey.getKeySecretHash(),
                apiKey.getPreviousKeySecretHash(),
                apiKey.getGracePeriodExpiredAt(),
                apiKey.getMerchant().getId(),
                apiKey.getEnvironment(),
                apiKey.isEnabled()
        );
        apiKeyCache.put(apiKey.getKeyId(), apiKeyCacheEntry);
        return apiKeyCacheEntry;
    }

    private boolean secretMatcher(String rawSecret, ApiKeyCacheEntry apiKeyCacheEntry) {
        if (BCRYPT.matches(rawSecret, apiKeyCacheEntry.keySecretHash())) {
            return true;
        }
        boolean isInGracePeriod = apiKeyCacheEntry.isInGracePeriod();
        return isInGracePeriod && apiKeyCacheEntry.previousKeySecretHash() != null && BCRYPT.matches(rawSecret, apiKeyCacheEntry.previousKeySecretHash());
    }

    private String[] decode(String header) {
        String encoded = header.substring(BASIC_PREFIX.length());
        String decoded = new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
        int colon = decoded.indexOf(':');
        if (colon < 1) return null;
        return new String[]{decoded.substring(0, colon), decoded.substring(colon + 1)};
    }
}

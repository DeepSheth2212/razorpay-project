package com.deepsheth.razorpay.common_lib.ratelimit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@RequiredArgsConstructor
@Slf4j
public class FixedWindowRateLimiter implements RateLimiter {

    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public RateLimitResult check(String key, int maxRequestsAllowed, long windowSeconds) {
        String redisKey = "rateLimit:fixed:" + key;
        Long count = stringRedisTemplate.opsForValue().increment(redisKey);
        if (count == null) {
            return RateLimitResult.allowed(maxRequestsAllowed);
            //count will be only null in the scenario when redis is not working, otherwise even if key is not found the increament() method will set the key and increament its value to 1.
        }
        if (count == 1) {
            //first time windows is getting created for this api key, so we define new window's expire time after which the window will be expired.
            stringRedisTemplate.expire(redisKey, Duration.ofSeconds(windowSeconds));
        }

        if (count > maxRequestsAllowed) {
            Long ttl = stringRedisTemplate.getExpire(redisKey, TimeUnit.SECONDS);
            int retryAfter = (ttl != null && ttl > 0) ? ttl.intValue() : (int) windowSeconds;
            return RateLimitResult.denied(retryAfter);
        }
        return RateLimitResult.allowed((int) (maxRequestsAllowed - count));
    }
}

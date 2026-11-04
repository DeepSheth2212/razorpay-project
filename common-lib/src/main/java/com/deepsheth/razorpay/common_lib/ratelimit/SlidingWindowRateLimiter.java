package com.deepsheth.razorpay.common_lib.ratelimit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
public class SlidingWindowRateLimiter implements RateLimiter {

    private final StringRedisTemplate redis;

    @Override
    public RateLimitResult check(String key, int maxRequestsAllowed, long windowSeconds) {

        long nowMs = System.currentTimeMillis();
        long floorMs = nowMs - (windowSeconds * 1000); //time from where our window starts

        String redisKey = "rateLimit:sliding:" + key;
        var zset = redis.opsForZSet(); //ZSet sorted set implementation // For each key one sorted set is created. that set have requests coming for that api key with their MS as their score.

        //first we want to remove elements for this key which are in this set before our floorMs (older than our window)
        //in this sorted set each element is sorted based on its score and score is defined as MS value of that particular request. So elements having MS less than our FloorMS are older than our window.
        zset.removeRangeByScore(redisKey, Double.NEGATIVE_INFINITY, floorMs); //this function removes the element from the set with particular key and which lies between particular score range.

        Long count = zset.zCard(redisKey); //now count the remaining elements which are in our window.

        long current = count != null ? count : 0; //if somehow count is null that means redis is not working, but even in that scenario we want our server to serve request. (Fail open implementation and not fail close)

        if (current >= maxRequestsAllowed) {
            var oldest = zset.rangeWithScores(redisKey, 0, 0); //to find first number of set, which is oldest number. (this will return set)
            int retryAfter = 1;
            if (oldest != null && !oldest.isEmpty()) {
                Double oldestScore = oldest.iterator().next().getScore();
                if (oldestScore != null) {
                    long windowExpiresMs = oldestScore.longValue() + windowSeconds * 1000;
                    retryAfter = (int) Math.ceil((windowExpiresMs - nowMs) / 1000.0);
                }
            }
            return RateLimitResult.denied(retryAfter);
        }
        zset.add(redisKey, UUID.randomUUID().toString(), nowMs);
        redis.expire(redisKey, Duration.ofSeconds(windowSeconds + 1));
        return RateLimitResult.allowed((int) (maxRequestsAllowed - current - 1));
    }
}

package com.agroai.config;

import com.agroai.model.Farm;
import com.agroai.model.FarmMembership;
import com.agroai.model.Field;
import com.agroai.util.ScopedTtlCache;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Bounded, strictly scoped TTL caches for hot-path entity reads.
 * All cache keys include explicit resource/user scope to prevent cross-account leakage.
 * Mutations invalidate affected entries immediately in repository write methods.
 */
@Configuration
public class CacheConfig {

    @Bean(name = "farmCache")
    public ScopedTtlCache<String, Farm> farmCache(
            @Value("${agroai.cache.enabled:true}") boolean enabled,
            @Value("${agroai.cache.entity-ttl-ms:30000}") long ttlMs,
            @Value("${agroai.cache.max-size:2000}") int maxSize) {
        return new ScopedTtlCache<>("farm", maxSize, ttlMs, enabled);
    }

    @Bean(name = "fieldCache")
    public ScopedTtlCache<String, Field> fieldCache(
            @Value("${agroai.cache.enabled:true}") boolean enabled,
            @Value("${agroai.cache.entity-ttl-ms:30000}") long ttlMs,
            @Value("${agroai.cache.max-size:4000}") int maxSize) {
        return new ScopedTtlCache<>("field", maxSize, ttlMs, enabled);
    }

    @Bean(name = "membershipCache")
    public ScopedTtlCache<String, FarmMembership> membershipCache(
            @Value("${agroai.cache.enabled:true}") boolean enabled,
            @Value("${agroai.cache.entity-ttl-ms:30000}") long ttlMs,
            @Value("${agroai.cache.max-size:4000}") int maxSize) {
        return new ScopedTtlCache<>("membership", maxSize, ttlMs, enabled);
    }

    @Bean(name = "unreadCountCache")
    public ScopedTtlCache<String, Long> unreadCountCache(
            @Value("${agroai.cache.enabled:true}") boolean enabled,
            @Value("${agroai.cache.unread-ttl-ms:15000}") long ttlMs,
            @Value("${agroai.cache.max-size:4000}") int maxSize) {
        return new ScopedTtlCache<>("unreadCount", maxSize, ttlMs, enabled);
    }
}

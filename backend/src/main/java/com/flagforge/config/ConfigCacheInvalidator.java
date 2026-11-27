package com.flagforge.config;

import com.flagforge.tenant.Environment;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
public class ConfigCacheInvalidator {
    private final StringRedisTemplate redis;

    public ConfigCacheInvalidator(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void invalidate(Environment environment) {
        Runnable delete = () -> {
            try {
                redis.delete("flagforge:config:" + sha256(environment.getSdkKeyHash()));
            } catch (RuntimeException ignored) {
                // Cache expiry bounds stale data when Redis is unavailable.
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    delete.run();
                }
            });
        } else {
            delete.run();
        }
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}

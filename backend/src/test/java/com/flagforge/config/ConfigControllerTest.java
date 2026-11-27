package com.flagforge.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flagforge.flags.FeatureFlagRepository;
import com.flagforge.flags.TargetingRuleRepository;
import com.flagforge.tenant.Environment;
import com.flagforge.tenant.EnvironmentRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class ConfigControllerTest {
    @Test
    void readsConfigurationFromDatabaseWhenRedisIsUnavailable() {
        EnvironmentRepository environments = mock(EnvironmentRepository.class);
        FeatureFlagRepository flags = mock(FeatureFlagRepository.class);
        TargetingRuleRepository rules = mock(TargetingRuleRepository.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        Environment environment = new Environment(UUID.randomUUID(), "Production", "prod", "sdk-hash");
        when(environments.findBySdkKeyHash(anyString())).thenReturn(Optional.of(environment));
        when(flags.findAll()).thenReturn(List.of());
        when(redis.opsForValue()).thenThrow(new IllegalStateException("Redis unavailable"));
        ConfigController controller = new ConfigController(environments, flags, rules,
            redis, new ObjectMapper(), new SimpleMeterRegistry());

        ConfigController.ConfigSnapshot snapshot = controller.config("sdk-key");

        assertEquals(environment.getId(), snapshot.environmentId());
        assertEquals(1L, snapshot.version());
        assertEquals(List.of(), snapshot.flags());
    }
}

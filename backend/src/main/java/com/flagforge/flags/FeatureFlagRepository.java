package com.flagforge.flags;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
public interface FeatureFlagRepository extends JpaRepository<FeatureFlag,UUID>{
    Optional<FeatureFlag> findByEnvironmentIdAndKey(UUID environmentId,String key);
}

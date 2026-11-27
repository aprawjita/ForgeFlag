package com.flagforge.events;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;

public interface EvaluationEventRepository extends JpaRepository<EvaluationEvent, UUID> {
    long countByEnvironmentIdAndEvaluatedAtBetween(UUID environmentId, Instant from, Instant to);

    @Modifying
    @Query(value = "INSERT INTO evaluation_events " +
        "(id, event_id, environment_id, flag_key, user_key, variation, reason, evaluated_at) " +
        "VALUES (:id, :eventId, :environmentId, :flagKey, :userKey, :variation, :reason, :evaluatedAt) " +
        "ON CONFLICT (event_id) DO NOTHING", nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("eventId") UUID eventId,
        @Param("environmentId") UUID environmentId, @Param("flagKey") String flagKey,
        @Param("userKey") String userKey, @Param("variation") String variation,
        @Param("reason") String reason, @Param("evaluatedAt") Instant evaluatedAt);

    @Query("select e.variation as variation, count(e) as total from EvaluationEvent e " +
           "where e.environmentId = :environmentId and e.evaluatedAt between :from and :to " +
           "group by e.variation order by e.variation")
    List<VariationCount> countVariations(@Param("environmentId") UUID environmentId,
                                        @Param("from") Instant from, @Param("to") Instant to);

    interface VariationCount {
        String getVariation();
        long getTotal();
    }
}

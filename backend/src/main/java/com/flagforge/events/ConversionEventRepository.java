package com.flagforge.events;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversionEventRepository extends JpaRepository<ConversionEvent, UUID> {
    boolean existsByEventId(UUID eventId);
    List<ConversionEvent> findByExperimentId(UUID experimentId);
}

package com.flagforge.flags;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
public interface TargetingRuleRepository extends JpaRepository<TargetingRule,UUID>{List<TargetingRule> findByFlagIdOrderByPriorityAsc(UUID flagId);}

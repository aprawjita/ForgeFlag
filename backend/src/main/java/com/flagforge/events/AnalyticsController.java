package com.flagforge.events;

import com.flagforge.common.ApiException;
import com.flagforge.identity.Membership;
import com.flagforge.identity.MembershipRepository;
import com.flagforge.identity.Role;
import com.flagforge.identity.UserAccount;
import com.flagforge.identity.UserAccountRepository;
import com.flagforge.tenant.Environment;
import com.flagforge.tenant.EnvironmentRepository;
import com.flagforge.tenant.Project;
import com.flagforge.tenant.ProjectRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/environments/{environmentId}/analytics")
public class AnalyticsController {
    private final EvaluationEventRepository events;
    private final EnvironmentRepository environments;
    private final ProjectRepository projects;
    private final MembershipRepository memberships;
    private final UserAccountRepository users;

    public AnalyticsController(EvaluationEventRepository events, EnvironmentRepository environments,
                               ProjectRepository projects, MembershipRepository memberships,
                               UserAccountRepository users) {
        this.events = events;
        this.environments = environments;
        this.projects = projects;
        this.memberships = memberships;
        this.users = users;
    }

    public record EvaluationAnalytics(long total, Map<String, Long> byVariation,
                                      Instant from, Instant to) {}

    @GetMapping("/evaluations")
    public EvaluationAnalytics evaluations(@PathVariable UUID environmentId,
            @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
            Authentication authentication) {
        Environment environment = environments.findById(environmentId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Environment not found"));
        Project project = projects.findById(environment.getProjectId())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Project not found"));
        if (authentication == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "Unauthenticated");
        UserAccount user = users.findByEmailIgnoreCase(authentication.getName())
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Unauthenticated"));
        Membership membership = memberships.findByOrganizationIdAndUserId(project.getOrganizationId(), user.getId())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Organization not found"));
        if (membership.getRole() != Role.OWNER && membership.getRole() != Role.ADMIN
                && membership.getRole() != Role.DEVELOPER && membership.getRole() != Role.READ_ONLY) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Insufficient role");
        }

        Instant end = to == null ? Instant.now() : to;
        Instant start = from == null ? end.minus(30, ChronoUnit.DAYS) : from;
        if (start.isAfter(end)) throw new ApiException(HttpStatus.BAD_REQUEST, "'from' must be before 'to'");
        Map<String, Long> byVariation = new LinkedHashMap<>();
        for (EvaluationEventRepository.VariationCount row : events.countVariations(environmentId, start, end)) {
            byVariation.put(row.getVariation(), row.getTotal());
        }
        return new EvaluationAnalytics(
            events.countByEnvironmentIdAndEvaluatedAtBetween(environmentId, start, end),
            byVariation, start, end);
    }
}

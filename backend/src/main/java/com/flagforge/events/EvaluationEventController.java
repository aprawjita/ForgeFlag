package com.flagforge.events;

import com.flagforge.common.ApiException;
import com.flagforge.tenant.Environment;
import com.flagforge.tenant.EnvironmentRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sdk")
public class EvaluationEventController {
    private final EnvironmentRepository environments;
    private final EvaluationEventService eventService;

    public EvaluationEventController(EnvironmentRepository environments, EvaluationEventService eventService) {
        this.environments = environments;
        this.eventService = eventService;
    }

    public record EventRequest(@NotNull UUID eventId, @NotBlank @Size(max = 100) String flagKey,
                               @NotBlank @Size(max = 255) String userKey,
                               @NotBlank @Size(max = 100) String variation,
                               @NotBlank @Size(max = 100) String reason, Instant evaluatedAt) {}
    public record BatchRequest(@NotNull @Size(min = 1, max = 500) List<@Valid EventRequest> events) {}

    @PostMapping("/evaluation-events")
    public EvaluationEventService.IngestionResult ingest(
            @RequestHeader("X-SDK-Key") String sdkKey, @RequestBody @Valid BatchRequest request) {
        String hash = sha256(sdkKey);
        Environment environment = environments.findBySdkKeyHash(hash)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid SDK key"));
        List<EvaluationEventService.IncomingEvent> events = request.events().stream()
            .map(event -> new EvaluationEventService.IncomingEvent(event.eventId(), event.flagKey(),
                event.userKey(), event.variation(), event.reason(), event.evaluatedAt()))
            .toList();
        return eventService.ingest(environment.getId(), events);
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

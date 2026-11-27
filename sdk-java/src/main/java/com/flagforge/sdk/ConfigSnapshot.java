package com.flagforge.sdk;

import java.util.Collections;
import java.util.List;

public record ConfigSnapshot(String environmentId, long version, List<FlagSnapshot> flags) {
    public ConfigSnapshot {
        environmentId = environmentId == null ? "" : environmentId;
        flags = flags == null ? Collections.emptyList() : List.copyOf(flags);
    }

    public record RuleSnapshot(
        String id,
        int priority,
        String attribute,
        String operator,
        String value,
        String serveVariation
    ) {}

    public record FlagSnapshot(
        String key,
        String name,
        boolean enabled,
        boolean archived,
        String defaultVariation,
        int percentage,
        String rolloutSalt,
        long version,
        List<RuleSnapshot> rules
    ) {
        public FlagSnapshot {
            rules = rules == null ? Collections.emptyList() : List.copyOf(rules);
        }
    }
}

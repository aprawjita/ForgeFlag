package com.flagforge.sdk;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record UserContext(String key, Map<String, String> attributes) {
    public UserContext {
        attributes = attributes == null
            ? Collections.emptyMap()
            : Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("User key must not be blank");
        }
    }

    public static UserContext of(String key) {
        return new UserContext(key, Collections.emptyMap());
    }
}

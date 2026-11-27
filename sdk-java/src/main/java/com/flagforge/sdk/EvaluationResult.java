package com.flagforge.sdk;

public record EvaluationResult(
    boolean enabled,
    String value,
    String reason,
    long configVersion,
    String ruleId
) {}

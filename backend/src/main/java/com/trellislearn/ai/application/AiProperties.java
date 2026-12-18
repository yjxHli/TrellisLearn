package com.trellislearn.ai.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "trellis.ai")
public record AiProperties(
        boolean allowInsecureLocal,
        Duration connectTimeout,
        Duration requestTimeout,
        int defaultMaxOutputTokens,
        String credentialKeyReference) {
}

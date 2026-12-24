package com.krikbuzz.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties("app")
public record AppProps(String jwtSecret, List<String> allowedOrigins, String adminEmail, String adminPassword,
                       boolean redisEnabled, boolean simulatorEnabled, long simulatorIntervalMs,
                       int retentionHours, Gemini gemini) {
    public record Gemini(String apiKey, String model, String baseUrl, int commentaryPerMinute) { }
}

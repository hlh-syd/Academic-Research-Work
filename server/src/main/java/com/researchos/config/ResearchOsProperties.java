package com.researchos.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "research-os")
public record ResearchOsProperties(
    String jwtSecret,
    long tokenTtlSeconds,
    String uploadDir,
    long maxAvatarBytes,
    Ai ai,
    Search search
) {
  public record Ai(String provider, String baseUrl, String apiKey, String model) {}
  public record Search(String academicProviderUrl, String webProviderUrl) {}
}


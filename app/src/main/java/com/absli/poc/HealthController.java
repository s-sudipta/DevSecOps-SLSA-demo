package com.absli.poc;

import java.time.Instant;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final String appName;
    private final String appVersion;

    public HealthController(
            @Value("${spring.application.name:supplychain-demo}") String appName,
            @Value("${app.version:0.1.0}") String appVersion) {
        this.appName = appName;
        this.appVersion = appVersion;
    }

    @GetMapping("/")
    public Map<String, Object> root() {
        return Map.of(
                "service", appName,
                "version", appVersion,
                "status", "UP",
                "module", "Module 07 - Identity, Signing & Provenance PoC",
                "timestamp", Instant.now().toString()
        );
    }

    @GetMapping("/api/info")
    public Map<String, Object> info() {
        return Map.of(
                "service", appName,
                "version", appVersion,
                "signingMode", "Sigstore Cosign Keyless OIDC + Rekor (Phase 1)"
        );
    }
}

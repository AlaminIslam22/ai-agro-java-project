package com.agroai.controller;

import com.agroai.config.DataMode;
import com.agroai.dto.ApiResponse;
import com.agroai.service.AiServiceHealthClient;
import com.agroai.service.FirebaseHealthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/health")
public class HealthController {

    private final FirebaseHealthService firebaseHealthService;
    private final AiServiceHealthClient aiServiceHealthClient;
    private final DataMode dataMode;

    public HealthController(FirebaseHealthService firebaseHealthService,
                            AiServiceHealthClient aiServiceHealthClient) {
        this(firebaseHealthService, aiServiceHealthClient, "PRODUCTION");
    }

    @org.springframework.beans.factory.annotation.Autowired
    public HealthController(FirebaseHealthService firebaseHealthService,
                            AiServiceHealthClient aiServiceHealthClient,
                            @Value("${agroai.data-mode:PRODUCTION}") String rawDataMode) {
        this.firebaseHealthService = firebaseHealthService;
        this.aiServiceHealthClient = aiServiceHealthClient;
        this.dataMode = DataMode.fromProperty(rawDataMode);
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> getHealth() {
        Map<String, Object> healthData = Map.of(
                "status", "UP",
                "service", "agroai-backend",
                "version", "0.0.1-SNAPSHOT"
        );
        return ResponseEntity.ok(ApiResponse.success(healthData, "Service is healthy"));
    }

    @GetMapping("/firebase")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getFirebaseHealth() {
        Map<String, Object> diagnostics = firebaseHealthService.getFirebaseDiagnostics();
        return ResponseEntity.ok(ApiResponse.success(diagnostics, "Firebase health diagnostics completed"));
    }

    @GetMapping("/ai")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAiHealth() {
        Map<String, Object> aiDiagnostics = aiServiceHealthClient.checkAiServiceHealth();
        return ResponseEntity.ok(ApiResponse.success(aiDiagnostics, "AI service health check completed"));
    }

    @GetMapping("/data-mode")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDataMode() {
        boolean testing = dataMode.isTesting();
        Map<String, Object> body = Map.of(
                "dataMode", dataMode.name(),
                "demoInputsEnabledForAi", testing,
                "physicalSensors", java.util.List.of("FC-28", "DHT11"),
                "warning", testing
                        ? "TESTING MODE active: demo data is permitted as AI input alongside real FC-28 and DHT11 readings."
                        : "PRODUCTION MODE active: real and verified inputs only."
        );
        return ResponseEntity.ok(ApiResponse.success(body, "Active data mode retrieved"));
    }
}

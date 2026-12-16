package com.paytm.kavach.controller;

import com.paytm.kavach.service.GeminiClientService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class HealthController {

    private final GeminiClientService geminiClientService;

    public HealthController(GeminiClientService geminiClientService) {
        this.geminiClientService = geminiClientService;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "service", "paytm-kavach-ai-backend",
                "geminiConfigured", geminiClientService.isServerKeyConfigured()
        );
    }
}

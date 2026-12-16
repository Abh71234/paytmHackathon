package com.paytm.kavach.controller;

import com.paytm.kavach.service.GeminiClientService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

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

    @RestControllerAdvice
    public static class ApiExceptionAdvice {

        @ExceptionHandler(IllegalArgumentException.class)
        public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", ex.getMessage()));
        }
    }
}

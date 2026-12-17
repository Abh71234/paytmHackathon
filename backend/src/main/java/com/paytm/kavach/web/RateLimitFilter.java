package com.paytm.kavach.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fixed-window, in-memory, per-client rate limit on the AI analysis endpoints.
 * Good enough for a single-instance prototype; use a shared store (e.g. Redis)
 * if the service is ever scaled out.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MILLIS = 60_000;
    private static final int MAX_TRACKED_CLIENTS = 10_000;

    private final int limitPerWindow;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitFilter(@Value("${kavach.rate-limit.requests-per-minute:20}") int limitPerWindow) {
        this.limitPerWindow = limitPerWindow;
    }

    private static final class Window {
        long start;
        int count;

        Window(long start) {
            this.start = start;
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod()) || !request.getRequestURI().endsWith("/analyze");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long now = System.currentTimeMillis();
        if (windows.size() > MAX_TRACKED_CLIENTS) {
            windows.values().removeIf(w -> now - w.start >= WINDOW_MILLIS);
        }

        Window window = windows.computeIfAbsent(clientKey(request), k -> new Window(now));
        boolean allowed;
        long retryAfterSeconds;
        synchronized (window) {
            if (now - window.start >= WINDOW_MILLIS) {
                window.start = now;
                window.count = 0;
            }
            window.count++;
            allowed = window.count <= limitPerWindow;
            retryAfterSeconds = Math.max(1, (WINDOW_MILLIS - (now - window.start)) / 1000);
        }

        if (!allowed) {
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            JsonErrors.write(response, 429,
                    "Too many analysis requests. Please wait " + retryAfterSeconds + " seconds and try again.");
            return;
        }
        chain.doFilter(request, response);
    }

    /** Behind Render's proxy the real client is the first X-Forwarded-For entry. */
    static String clientKey(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}

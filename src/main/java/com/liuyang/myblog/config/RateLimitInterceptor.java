package com.liuyang.myblog.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.liuyang.myblog.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 轻量级有界内存限流拦截器（零外部依赖，适配 1.6G 小内存服务器）
 *
 * 针对高风险公开写接口实施按 IP 固定窗口频控，防止登录爆破、评论灌水与小宠物接口刷爆堆内存：
 * - POST /auth/login       : 每分钟最多 10 次
 * - POST /comments         : 每分钟最多 5 次
 * - POST /agent/pet/bubble : 每分钟最多 30 次
 */
@Slf4j
@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private static final long WINDOW_MS = 60_000L;
    private static final int MAX_ENTRIES = 4096;

    private static final int LOGIN_LIMIT = 10;
    private static final int COMMENT_LIMIT = 5;
    private static final int PET_BUBBLE_LIMIT = 30;

    private final ObjectMapper objectMapper;

    private final Map<String, WindowCounter> counters = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, WindowCounter> eldest) {
            return size() > MAX_ENTRIES;
        }
    };

    public RateLimitInterceptor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!HttpMethod.POST.matches(request.getMethod())) {
            return true;
        }

        String path = resolvePath(request);
        int limit = resolveLimit(path);
        if (limit <= 0) {
            return true;
        }

        String clientIp = resolveClientIp(request);
        String key = path + "|" + clientIp;
        if (tryAcquire(key, limit)) {
            return true;
        }

        log.warn("触发接口频控 path={}, ip={}", path, clientIp);
        response.setStatus(429);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(ApiResponse.fail(429, "请求过于频繁，请稍后再试")));
        return false;
    }

    private int resolveLimit(String path) {
        return switch (path) {
            case "/auth/login" -> LOGIN_LIMIT;
            case "/comments" -> COMMENT_LIMIT;
            case "/agent/pet/bubble" -> PET_BUBBLE_LIMIT;
            default -> 0;
        };
    }

    private boolean tryAcquire(String key, int limit) {
        long now = System.currentTimeMillis();
        synchronized (counters) {
            WindowCounter counter = counters.get(key);
            if (counter == null || (now - counter.windowStartMs) >= WINDOW_MS) {
                if (counters.size() >= MAX_ENTRIES) {
                    counters.entrySet().removeIf(entry -> (now - entry.getValue().windowStartMs) >= WINDOW_MS);
                }
                counters.put(key, new WindowCounter(now, 1));
                return true;
            }
            if (counter.count >= limit) {
                return false;
            }
            counter.count++;
            return true;
        }
    }

    private String resolvePath(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        if (servletPath != null && !servletPath.isEmpty()) {
            return servletPath;
        }
        String requestUri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (requestUri == null) {
            return "";
        }
        if (contextPath != null && !contextPath.isEmpty() && requestUri.startsWith(contextPath)) {
            return requestUri.substring(contextPath.length());
        }
        return requestUri;
    }

    private String resolveClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Real-IP");
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank() && !"unknown".equalsIgnoreCase(forwarded)) {
                ip = forwarded.contains(",") ? forwarded.split(",")[0].trim() : forwarded.trim();
            }
        }
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        if (ip == null) {
            return "unknown";
        }
        return ip.length() > 64 ? ip.substring(0, 64) : ip;
    }

    private static class WindowCounter {
        final long windowStartMs;
        int count;

        WindowCounter(long windowStartMs, int count) {
            this.windowStartMs = windowStartMs;
            this.count = count;
        }
    }
}

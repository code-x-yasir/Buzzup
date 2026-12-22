package com.buzzup.config;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

// single-instance limiter: 30 auth requests per IP per minute
@Component
public class RateLimitFilter extends OncePerRequestFilter {
    private final ConcurrentHashMap<String, Integer> hits = new ConcurrentHashMap<>();
    private long window;

    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        long now = System.currentTimeMillis() / 60_000;
        synchronized (this) { if (now != window) { hits.clear(); window = now; } }
        if (req.getRequestURI().startsWith("/api/auth/") && hits.merge(req.getRemoteAddr(), 1, Integer::sum) > 30) {
            res.sendError(429);
            return;
        }
        chain.doFilter(req, res);
    }
}

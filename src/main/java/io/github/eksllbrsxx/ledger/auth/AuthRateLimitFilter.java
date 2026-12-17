package io.github.eksllbrsxx.ledger.auth;

import io.github.eksllbrsxx.ledger.common.ProblemResponses;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Limits sign-up and sign-in attempts per client IP with a fixed window (default 10 per
 * minute), to slow down password guessing. Over the limit: {@code 429} with {@code Retry-After}.
 *
 * <p>Counts live in memory, so each instance counts separately. That is enough for one
 * instance; several instances behind a load balancer would need a shared store (e.g. Redis)
 * or the gateway's rate limiting. The client IP is the TCP peer address; behind a proxy, set
 * {@code server.forward-headers-strategy} so it is the real client.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class AuthRateLimitFilter extends OncePerRequestFilter {

    private final AuthRateLimitProperties limits;
    private final Clock clock;
    private final ProblemResponses problems;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    AuthRateLimitFilter(AuthRateLimitProperties limits, Clock clock, ProblemResponses problems) {
        this.limits = limits;
        this.clock = clock;
        this.problems = problems;
    }

    private record Window(Instant start, int count) {
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var now = clock.instant();
        var window = windows.compute(request.getRemoteAddr(), (ip, current) ->
                current == null || !now.isBefore(current.start().plus(limits.window()))
                        ? new Window(now, 1)
                        : new Window(current.start(), current.count() + 1));

        if (window.count() > limits.permits()) {
            var retryAfter = Math.max(1, window.start().plus(limits.window()).getEpochSecond() - now.getEpochSecond());
            response.setHeader("Retry-After", Long.toString(retryAfter));
            problems.write(request, response, HttpStatus.TOO_MANY_REQUESTS, "Too many requests",
                    "Too many sign-in or sign-up attempts. Try again in " + retryAfter + " seconds.");
            return;
        }

        if (windows.size() > 10_000) {
            windows.values().removeIf(w -> !now.isBefore(w.start().plus(limits.window()))); // forget old windows
        }

        chain.doFilter(request, response);
    }
}

package com.localys.marketplace.config;

import com.localys.marketplace.model.CustomUserDetails;
import com.localys.marketplace.service.RateLimitService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Limits the write actions bots abuse: sign-up, sign-in, contact form, listings, messages, offers
 * and reports. Runs after {@link JwtFilter}, so signed-in users are counted by account (several
 * people behind one address are not punished together) and anonymous requests by IP address.
 *
 * <p>The IP is {@code request.getRemoteAddr()}: behind nginx, Tomcat's RemoteIpValve
 * ({@code server.forward-headers-strategy: native}) replaces it with the client address from
 * {@code X-Forwarded-For}, trusting only proxies on private networks.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    enum Scope { IP, USER }

    record Rule(String name, String method, String pattern, int limit, Duration window, Scope scope) {}

    static final List<Rule> RULES = List.of(
            new Rule("login", "POST", "/auth/login", 10, Duration.ofMinutes(5), Scope.IP),
            new Rule("register", "POST", "/auth/register", 5, Duration.ofHours(1), Scope.IP),
            new Rule("password-forgot", "POST", "/auth/password/forgot", 5, Duration.ofHours(1), Scope.IP),
            new Rule("password-reset", "POST", "/auth/password/reset", 10, Duration.ofHours(1), Scope.IP),
            new Rule("email-verify", "POST", "/auth/email/verify", 20, Duration.ofHours(1), Scope.IP),
            new Rule("email-verify-resend", "POST", "/api/users/me/verification-email", 5, Duration.ofHours(1), Scope.USER),
            new Rule("contact", "POST", "/api/contact", 5, Duration.ofHours(1), Scope.IP),
            new Rule("listing-views", "POST", "/api/products/*/view", 300, Duration.ofHours(1), Scope.IP),
            new Rule("listing-create", "POST", "/api/listings", 30, Duration.ofDays(1), Scope.USER),
            new Rule("listing-images", "POST", "/api/listings/*/images", 100, Duration.ofHours(1), Scope.USER),
            new Rule("messages", "POST", "/api/conversations/*/messages", 30, Duration.ofMinutes(1), Scope.USER),
            new Rule("messages", "POST", "/api/conversations/*/images", 30, Duration.ofMinutes(1), Scope.USER),
            new Rule("conversation-start", "POST", "/api/conversations/with/*", 20, Duration.ofHours(1), Scope.USER),
            new Rule("offers", "POST", "/api/offers", 30, Duration.ofHours(1), Scope.USER),
            new Rule("reports", "POST", "/api/reports", 20, Duration.ofDays(1), Scope.USER),
            new Rule("export", "GET", "/api/users/me/export", 5, Duration.ofHours(1), Scope.USER),
            new Rule("push-subscribe", "POST", "/api/push/subscriptions", 20, Duration.ofHours(1), Scope.USER)
    );

    private final RateLimitService rateLimitService;
    private final AntPathMatcher matcher = new AntPathMatcher();

    public RateLimitFilter(RateLimitService rateLimitService) {
        this.rateLimitService = rateLimitService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<Rule> rule = match(request);
        if (rule.isPresent()) {
            Rule r = rule.get();
            long retryAfter = rateLimitService.tryAcquire(r.name() + ":" + clientKey(request, r.scope()), r.limit(), r.window());
            if (retryAfter > 0) {
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter));
                response.setContentType("application/json");
                response.getWriter().write("{\"code\":\"RATE_LIMITED\",\"message\":\"Too many requests. Please try again later.\","
                        + "\"retryAfterSeconds\":" + retryAfter + "}");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    Optional<Rule> match(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) {
            path = request.getRequestURI();
        }
        for (Rule rule : RULES) {
            if (rule.method().equalsIgnoreCase(request.getMethod()) && matcher.match(rule.pattern(), path)) {
                return Optional.of(rule);
            }
        }
        return Optional.empty();
    }

    private String clientKey(HttpServletRequest request, Scope scope) {
        if (scope == Scope.USER) {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.getPrincipal() instanceof CustomUserDetails user) {
                return "user:" + user.getUserId();
            }
        }
        return "ip:" + request.getRemoteAddr();
    }
}

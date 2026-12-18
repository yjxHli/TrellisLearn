package com.trellislearn.identity.interfaces;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.trellislearn.common.error.ApiErrorResponse;
import com.trellislearn.common.web.TraceIdFilter;
import com.trellislearn.identity.application.AuthModels;
import com.trellislearn.identity.application.AuthService;
import com.trellislearn.identity.application.Tokens;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;
import java.util.Set;

/**
 * 业务 API 默认需要 Owner 会话；Cookie 会话的写操作启用 CSRF 双提交校验（plan.md 4.1 / 5.1）。
 * 认证服务异常时拒绝未认证访问，不降级为匿名访问（AC-191）。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuthSessionFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AuthSessionFilter.class);
    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/api/v1/auth/initialize",
            "/api/v1/auth/login",
            "/api/v1/auth/recovery");
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    private final AuthService authService;
    private final ObjectMapper objectMapper;

    public AuthSessionFilter(AuthService authService, ObjectMapper objectMapper) {
        this.authService = authService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !path.startsWith("/api/") || PUBLIC_PATHS.contains(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        Optional<AuthModels.AuthenticatedSession> session;
        try {
            session = authService.authenticate(AuthCookies.cookieValue(request, AuthCookies.SESSION_COOKIE));
        } catch (RuntimeException ex) {
            // 认证服务异常：拒绝访问，不降级匿名；日志仅记录类型与脱敏消息
            log.warn("认证服务异常，拒绝请求 traceId={} type={}", MDC.get(TraceIdFilter.MDC_KEY),
                    ex.getClass().getSimpleName());
            session = Optional.empty();
        }
        if (session.isEmpty()) {
            writeError(response, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "未认证或会话已失效");
            return;
        }
        if (!SAFE_METHODS.contains(request.getMethod()) && !csrfValid(request)) {
            writeError(response, HttpStatus.FORBIDDEN, "FORBIDDEN", "CSRF 校验失败");
            return;
        }
        request.setAttribute(AuthCookies.AUTH_ATTRIBUTE, session.get());
        filterChain.doFilter(request, response);
    }

    private boolean csrfValid(HttpServletRequest request) {
        String cookieToken = AuthCookies.cookieValue(request, AuthCookies.CSRF_COOKIE);
        String headerToken = request.getHeader(AuthCookies.CSRF_HEADER);
        if (cookieToken == null || headerToken == null) {
            return false;
        }
        return Tokens.constantTimeEquals(cookieToken, headerToken);
    }

    private void writeError(HttpServletResponse response, HttpStatus status, String code, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(),
                ApiErrorResponse.of(code, message, TraceIdFilter.currentTraceId()));
    }
}

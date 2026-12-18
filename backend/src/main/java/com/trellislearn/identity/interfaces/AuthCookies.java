package com.trellislearn.identity.interfaces;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseCookie;

import java.time.Duration;

/**
 * 会话 Cookie 与 CSRF Cookie 约定（HttpOnly + SameSite=Strict；HTTPS 场景启用 Secure）。
 */
public final class AuthCookies {

    public static final String SESSION_COOKIE = "TRELLIS_SESSION";
    public static final String CSRF_COOKIE = "XSRF-TOKEN";
    public static final String CSRF_HEADER = "X-CSRF-Token";
    public static final String AUTH_ATTRIBUTE = "trellis.auth.session";

    private AuthCookies() {
    }

    public static ResponseCookie sessionCookie(String token, Duration maxAge, boolean secure) {
        return ResponseCookie.from(SESSION_COOKIE, token)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path("/")
                .maxAge(maxAge)
                .build();
    }

    public static ResponseCookie csrfCookie(String token, Duration maxAge, boolean secure) {
        return ResponseCookie.from(CSRF_COOKIE, token)
                .httpOnly(false)
                .secure(secure)
                .sameSite("Strict")
                .path("/")
                .maxAge(maxAge)
                .build();
    }

    public static ResponseCookie clearCookie(String name, boolean httpOnly, boolean secure) {
        return ResponseCookie.from(name, "")
                .httpOnly(httpOnly)
                .secure(secure)
                .sameSite("Strict")
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
    }

    public static String cookieValue(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (cookie.getName().equals(name)) {
                return cookie.getValue();
            }
        }
        return null;
    }
}

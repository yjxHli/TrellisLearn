package com.trellislearn.identity.interfaces;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.trellislearn.identity.application.AuthModels;
import com.trellislearn.identity.application.AuthProperties;
import com.trellislearn.identity.application.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;

/**
 * Owner 认证接口（plan.md 4.2 路由骨架）。
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final AccessBoundaryResolver boundaryResolver;
    private final AuthProperties properties;

    public AuthController(AuthService authService, AccessBoundaryResolver boundaryResolver,
                          AuthProperties properties) {
        this.authService = authService;
        this.boundaryResolver = boundaryResolver;
        this.properties = properties;
    }

    @PostMapping("/initialize")
    @ResponseStatus(HttpStatus.CREATED)
    public InitializeResponse initialize(@Valid @RequestBody InitializeRequest request) {
        boolean totpEnabled = request.totpEnabled() == null || request.totpEnabled();
        AuthModels.InitializeResult result = authService.initialize(
                new AuthModels.InitializeCommand(request.username().trim(), request.password(), totpEnabled));
        return new InitializeResponse(result.initialized(), result.username(), result.totpEnabled(),
                result.totpSecret(), result.totpOtpauthUri(), result.recoveryCodes());
    }

    @PostMapping("/recovery")
    public RecoveryResponse recovery(@Valid @RequestBody RecoveryRequest request, HttpServletRequest httpRequest) {
        AuthModels.RecoveryResult result = authService.recover(
                new AuthModels.RecoveryCommand(request.username().trim(), request.recoveryCode(),
                        request.newPassword()),
                httpRequest.getRemoteAddr());
        return new RecoveryResponse(result.recovered(), result.recoveryCodes());
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request,
                                               HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        boolean untrusted = boundaryResolver.isUntrusted(httpRequest);
        String existingToken = AuthCookies.cookieValue(httpRequest, AuthCookies.SESSION_COOKIE);
        AuthModels.LoginResult result = authService.login(
                new AuthModels.LoginCommand(request.username().trim(), request.password(), request.totpCode()),
                httpRequest.getRemoteAddr(), untrusted, existingToken);

        boolean secure = cookieSecure(httpRequest);
        Duration maxAge = Duration.between(Instant.now(), result.expiresAt());
        if (maxAge.isNegative()) {
            maxAge = Duration.ZERO;
        }
        httpResponse.addHeader(HttpHeaders.SET_COOKIE,
                AuthCookies.sessionCookie(result.sessionToken(), maxAge, secure).toString());
        httpResponse.addHeader(HttpHeaders.SET_COOKIE,
                AuthCookies.csrfCookie(result.csrfToken(), maxAge, secure).toString());
        return ResponseEntity.ok(new LoginResponse(result.authenticated(), result.username(), result.csrfToken(),
                result.expiresAt(), result.totpEnabled()));
    }

    @GetMapping("/me")
    public MeResponse me(@RequestAttribute(AuthCookies.AUTH_ATTRIBUTE) AuthModels.AuthenticatedSession session) {
        return new MeResponse(session.username(), session.totpEnabled());
    }

    @PostMapping("/logout")
    public LogoutResponse logout(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        authService.logout(AuthCookies.cookieValue(httpRequest, AuthCookies.SESSION_COOKIE));
        boolean secure = cookieSecure(httpRequest);
        httpResponse.addHeader(HttpHeaders.SET_COOKIE,
                AuthCookies.clearCookie(AuthCookies.SESSION_COOKIE, true, secure).toString());
        httpResponse.addHeader(HttpHeaders.SET_COOKIE,
                AuthCookies.clearCookie(AuthCookies.CSRF_COOKIE, false, secure).toString());
        return new LogoutResponse(true);
    }

    @PutMapping("/password")
    public PasswordChangedResponse changePassword(
            @RequestAttribute(AuthCookies.AUTH_ATTRIBUTE) AuthModels.AuthenticatedSession session,
            @Valid @RequestBody PasswordChangeRequest request) {
        authService.changePassword(session, request.currentPassword(), request.newPassword());
        return new PasswordChangedResponse(true);
    }

    private boolean cookieSecure(HttpServletRequest request) {
        return request.isSecure() || properties.cookie().secure();
    }

    public record InitializeRequest(
            @NotBlank(message = "用户名不能为空") @Size(max = 128, message = "用户名过长") String username,
            @NotBlank(message = "密码不能为空") @Size(min = 8, max = 128, message = "密码长度需为 8～128 位") String password,
            Boolean totpEnabled) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record InitializeResponse(boolean initialized, String username, boolean totpEnabled,
                                     String totpSecret, String totpOtpauthUri,
                                     java.util.List<String> recoveryCodes) {
    }

    public record RecoveryRequest(
            @NotBlank(message = "用户名不能为空") String username,
            @NotBlank(message = "恢复码不能为空") String recoveryCode,
            @NotBlank(message = "新密码不能为空") @Size(min = 8, max = 128, message = "新密码长度需为 8～128 位") String newPassword) {
    }

    public record RecoveryResponse(boolean recovered, java.util.List<String> recoveryCodes) {
    }

    public record LoginRequest(
            @NotBlank(message = "用户名不能为空") String username,
            @NotBlank(message = "密码不能为空") String password,
            String totpCode) {
    }

    public record LoginResponse(boolean authenticated, String username, String csrfToken, Instant expiresAt,
                                boolean totpEnabled) {
    }

    public record MeResponse(String username, boolean totpEnabled) {
    }

    public record LogoutResponse(boolean revoked) {
    }

    public record PasswordChangeRequest(
            @NotBlank(message = "当前密码不能为空") String currentPassword,
            @NotBlank(message = "新密码不能为空") @Size(min = 8, max = 128, message = "新密码长度需为 8～128 位") String newPassword) {
    }

    public record PasswordChangedResponse(boolean changed) {
    }
}

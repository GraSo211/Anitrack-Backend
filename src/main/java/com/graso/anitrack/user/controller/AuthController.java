package com.graso.anitrack.user.controller;

import com.graso.anitrack.config.OAuthStateStore;
import com.graso.anitrack.user.client.myanimelist.dto.ResponseTokenRequest;
import com.graso.anitrack.user.service.AuthService;
import com.graso.anitrack.user.service.InvalidRefreshTokenException;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final long REFRESH_TOKEN_SECONDS = 60 * 60 * 24 * 30;
    private static final long SESSION_FRESH_SECONDS = 60 * 60 * 24 * 7;

    AuthService authService;
    String frontendUrl;
    boolean inProduction;

    public AuthController(AuthService authService, @Value("${application.frontend-url}") String frontendUrl, @Value("${application.in-production}") boolean inProduction) {
        this.authService = authService;
        this.frontendUrl = frontendUrl;
        this.inProduction = inProduction;

    }

    @GetMapping("/mal/url")
    public ResponseEntity<Map<String, String>> getUrl() {
        String url = authService.generateAuthorizationUrl();

        return ResponseEntity.ok(
                Map.of("url", url)
        );
    }

    @GetMapping("/mal/login")
    public void loginWithMAL(
            @RequestParam String code,
            @RequestParam String state,
            HttpServletResponse response
    ) throws IOException {
        OAuthStateStore.StateData stateData = authService.consumeState(state);

        if (stateData == null) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "State mismatch - possible CSRF attack");
            return;
        }

        String codeVerifier = stateData.codeVerifier();

        ResponseTokenRequest token =
                authService.loginWithMyAnimeList(code, codeVerifier);

        sessionCookies(token).forEach(cookie -> response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString()));

        response.setStatus(HttpServletResponse.SC_FOUND);
        response.setHeader("Location", frontendUrl + "/perfil");
    }

    @PostMapping("/refresh")
    public ResponseEntity<Void> refresh(@CookieValue(value = "refresh_token", required = false) String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            return withCookies(HttpStatus.NO_CONTENT, sessionCookies(authService.refresh(refreshToken)));
        } catch (InvalidRefreshTokenException e) {
            return withCookies(HttpStatus.UNAUTHORIZED, List.of(cookie("refresh_token", "", 0)));
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        return withCookies(HttpStatus.NO_CONTENT, List.of(
                cookie("access_token", "", 0),
                cookie("refresh_token", "", 0),
                cookie("session_fresh", "", 0)));
    }

    /** Mientras exista session_fresh el navegador no pide renovar. */
    private List<ResponseCookie> sessionCookies(ResponseTokenRequest token) {
        return List.of(
                cookie("access_token", token.accessToken(), token.expiresIn()),
                cookie("refresh_token", token.refreshToken(), REFRESH_TOKEN_SECONDS),
                cookie("session_fresh", "1", SESSION_FRESH_SECONDS));
    }

    private ResponseCookie cookie(String name, String value, long maxAge) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(name, value)
                .httpOnly(true)
                .path("/")
                .maxAge(maxAge);
        if (inProduction) {
            builder.secure(true).sameSite("None").domain(".anitrack.online");
        } else {
            builder.secure(false).sameSite("Lax");
        }
        return builder.build();
    }

    private static ResponseEntity<Void> withCookies(HttpStatus status, List<ResponseCookie> cookies) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, cookies.stream().map(ResponseCookie::toString).toArray(String[]::new))
                .build();
    }
}

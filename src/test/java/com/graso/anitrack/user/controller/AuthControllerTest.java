package com.graso.anitrack.user.controller;

import com.graso.anitrack.config.GlobalExceptionHandler;
import com.graso.anitrack.user.client.myanimelist.dto.ResponseTokenRequest;
import com.graso.anitrack.user.service.AuthService;
import com.graso.anitrack.user.service.InvalidRefreshTokenException;
import com.graso.anitrack.config.OAuthStateStore;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthControllerTest {

    private static final ResponseTokenRequest TOKENS = new ResponseTokenRequest("Bearer", 2415600, "new-access", "new-refresh");

    private final AuthService service = mock(AuthService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new AuthController(service, "http://localhost:3000", false))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void refreshSetsNewCookies() throws Exception {
        when(service.refresh("old")).thenReturn(TOKENS);

        mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie("refresh_token", "old")))
                .andExpect(status().isNoContent())
                .andExpect(cookie().value("access_token", "new-access"))
                .andExpect(cookie().maxAge("access_token", 2415600))
                .andExpect(cookie().httpOnly("access_token", true))
                .andExpect(cookie().value("refresh_token", "new-refresh"))
                .andExpect(cookie().maxAge("refresh_token", 2592000))
                .andExpect(cookie().httpOnly("refresh_token", true))
                .andExpect(cookie().value("session_fresh", "1"))
                .andExpect(cookie().maxAge("session_fresh", 604800))
                .andExpect(cookie().httpOnly("session_fresh", true));
    }

    @Test
    void rejectedRefreshOnlyClearsTheRefreshCookie() throws Exception {
        when(service.refresh("old")).thenThrow(new InvalidRefreshTokenException());

        mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie("refresh_token", "old")))
                .andExpect(status().isUnauthorized())
                .andExpect(cookie().maxAge("refresh_token", 0))
                .andExpect(cookie().doesNotExist("access_token"));
    }

    @Test
    void missingRefreshCookieIs401() throws Exception {
        mvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isUnauthorized());
        verify(service, never()).refresh(any());
    }

    @Test
    void malOutageKeepsCookies() throws Exception {
        when(service.refresh("old")).thenThrow(new RuntimeException("MAL token exchange failed (503)"));

        mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie("refresh_token", "old")))
                .andExpect(status().isInternalServerError())
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void loginCreatesSessionFresh() throws Exception {
        when(service.consumeState("s")).thenReturn(new OAuthStateStore.StateData("s", "verifier"));
        when(service.loginWithMyAnimeList("c", "verifier")).thenReturn(TOKENS);

        mvc.perform(get("/api/v1/auth/mal/login").param("code", "c").param("state", "s"))
                .andExpect(redirectedUrl("http://localhost:3000/perfil"))
                .andExpect(cookie().value("access_token", "new-access"))
                .andExpect(cookie().maxAge("session_fresh", 604800));
    }

    @Test
    void logoutClearsEveryCookie() throws Exception {
        mvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("access_token", 0))
                .andExpect(cookie().maxAge("refresh_token", 0))
                .andExpect(cookie().maxAge("session_fresh", 0));
    }
}

package com.graso.anitrack.game.controller;

import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.GameIntegrationTest;
import com.graso.anitrack.game.model.*;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** API pública con la seguridad real. */
class GameControllerTest extends GameIntegrationTest {

    private static final String API = "/api/v1/games";
    @Autowired WebApplicationContext context;
    private MockMvc mvc;
    private final String guest = UUID.randomUUID().toString();

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        catalogRepository.save(GameFixtures.anime(100, 1).romaji("Secreto").build());
        catalogRepository.save(GameFixtures.anime(1, 2).build());
        catalogService.invalidate();
        challenge(GameType.ANIDLE, TODAY, "{\"animeId\":100}");
        challenge(GameType.SCENE, TODAY);
    }

    @Test
    void guestsPlayWithoutSession() throws Exception {
        String body = mvc.perform(post(API + "/anidle/play").header("X-Guest-Id", guest))
                .andExpect(status().isOk()).andExpect(jsonPath("$.round.attemptsLeft").value(10))
                .andReturn().getResponse().getContentAsString();
        String playId = JsonPath.read(body, "$.playId");

        mvc.perform(post(API + "/plays/" + playId + "/submit").header("X-Guest-Id", guest)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"" + UUID.randomUUID() + "\",\"round\":0,\"animeId\":100}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.score").value(10000))
                .andExpect(jsonPath("$.summary[0].solution.anime.title").value("Secreto"));

        mvc.perform(get(API + "/today").header("X-Guest-Id", guest)).andExpect(status().isOk())
                .andExpect(jsonPath("$.streak").value(1))
                .andExpect(jsonPath("$.games[?(@.game=='anidle')].status").value("FINISHED"));
    }

    @Test
    void guestScoreMovesToTheAccountAndCannotBeRepeated() throws Exception {
        malUser("t", 7, "Ana");
        String body = mvc.perform(post(API + "/anidle/play").header("X-Guest-Id", guest)).andReturn().getResponse().getContentAsString();
        mvc.perform(post(API + "/plays/" + JsonPath.read(body, "$.playId") + "/submit").header("X-Guest-Id", guest)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestId\":\"" + UUID.randomUUID() + "\",\"round\":0,\"animeId\":100}")).andExpect(status().isOk());

        Cookie session = new Cookie("access_token", "t");
        mvc.perform(get(API + "/today").header("X-Guest-Id", guest).cookie(session))
                .andExpect(jsonPath("$.games[?(@.game=='anidle')].score").value(10000));
        mvc.perform(get(API + "/anidle/ranking").param("period", "hoy").cookie(session))
                .andExpect(jsonPath("$.entries[0].username").value("Ana")).andExpect(jsonPath("$.entries[0].score").value(10000));
        mvc.perform(post(API + "/anidle/play").cookie(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.finished").value(true)).andExpect(jsonPath("$.score").value(10000));
        // sin sesión y en el mismo navegador tampoco empieza de cero
        mvc.perform(post(API + "/anidle/play").header("X-Guest-Id", guest)).andExpect(jsonPath("$.score").exists());
    }

    @Test
    void accountsAppearInTheRanking() throws Exception {
        malUser("t", 7, "Ana");
        play(account(7, "Ana"), challengeRepository.findByGameTypeAndDay(GameType.ANIDLE, TODAY).orElseThrow(), 9000, true);
        mvc.perform(get(API + "/anidle/ranking").param("period", "hoy").cookie(new Cookie("access_token", "t")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.entries[0].username").value("Ana"))
                .andExpect(jsonPath("$.me.position").value(1));
        mvc.perform(get(API + "/today").cookie(new Cookie("access_token", "t")))
                .andExpect(jsonPath("$.games[?(@.game=='anidle')].position").value(1));
    }

    @Test
    void todayWorksForAnyone() throws Exception {
        mvc.perform(get(API + "/today")).andExpect(status().isOk())
                .andExpect(jsonPath("$.games", hasSize(4)))
                .andExpect(jsonPath("$.nextReset").value("2026-12-26T03:00:00Z"))
                .andExpect(jsonPath("$.games[?(@.game=='anidle')].status").value("NEW"))
                .andExpect(jsonPath("$.games[?(@.game=='anidle')].available").value(true))
                .andExpect(jsonPath("$.games[?(@.game=='escena')].available").value(false));
    }

    @Test
    void rejectsBadInput() throws Exception {
        mvc.perform(post(API + "/nada/play").header("X-Guest-Id", guest)).andExpect(status().isBadRequest());
        mvc.perform(post(API + "/anidle/play").header("X-Guest-Id", "123")).andExpect(status().isBadRequest());
        mvc.perform(post(API + "/anidle/play")).andExpect(status().isBadRequest());
        mvc.perform(get(API + "/anidle/ranking").param("period", "siglo")).andExpect(status().isBadRequest());
        mvc.perform(get(API + "/catalog").param("q", "x".repeat(81))).andExpect(status().isBadRequest());
        String five = "{\"name\":\"a\"},".repeat(5).replaceAll(",$", "");
        String url = API + "/plays/" + UUID.randomUUID() + "/submit";
        mvc.perform(post(url).header("X-Guest-Id", guest).contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestId\":\"" + UUID.randomUUID() + "\",\"round\":0,\"characters\":[" + five + "]}")).andExpect(status().isBadRequest());
        mvc.perform(post(url).header("X-Guest-Id", guest).contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestId\":\"" + UUID.randomUUID() + "\",\"round\":0,\"characters\":[{\"name\":\"" + "x".repeat(81) + "\"}]}")).andExpect(status().isBadRequest());
        mvc.perform(post(url).header("X-Guest-Id", guest).contentType(MediaType.APPLICATION_JSON)
                .content("{\"round\":0}")).andExpect(status().isBadRequest());
    }

    @Test
    void searchesTheCatalog() throws Exception {
        mvc.perform(get(API + "/catalog").param("q", "secr")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(100));
    }

    @Test
    void adminRoutesStayClosed() throws Exception {
        mvc.perform(get("/api/v1/admin/games/materials")).andExpect(status().isUnauthorized());
    }
}

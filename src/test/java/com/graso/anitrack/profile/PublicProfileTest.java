package com.graso.anitrack.profile;

import com.graso.anitrack.game.GameIntegrationTest;
import com.graso.anitrack.game.model.GameType;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PublicProfileTest extends GameIntegrationTest {

    private static final Cookie TOKEN = new Cookie("access_token", "t");

    @Autowired private WebApplicationContext context;
    @MockitoBean(name = "myAnimeListWebClientSecondVersion") private WebClient myAnimeList;

    private final AtomicInteger calls = new AtomicInteger();
    private HttpStatus malStatus = HttpStatus.OK;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        jdbc.execute("delete from public_profile");
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        WebClient mal = WebClient.builder().baseUrl("https://mal.test").exchangeFunction(request -> {
            calls.incrementAndGet();
            return Mono.just(ClientResponse.create(malStatus).header(HttpHeaders.CONTENT_TYPE, "application/json")
                    .body("""
                            {"data":[{"node":{"id":20,"title":"Naruto"},"list_status":{"status":"completed","score":8,"num_episodes_watched":220}}]}""")
                    .build());
        }).build();
        when(myAnimeList.get()).thenAnswer(call -> mal.get());
        malUser("t", 7, "Graso");
    }

    private void share(boolean showGames) throws Exception {
        mvc.perform(put("/api/v1/profile").cookie(TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showGames\":" + showGames + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true));
    }

    @Test
    void isOffUntilTheOwnerSharesIt() throws Exception {
        mvc.perform(get("/api/v1/profile").cookie(TOKEN)).andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false)).andExpect(jsonPath("$.username").value("Graso"));
        mvc.perform(get("/api/v1/profiles/graso")).andExpect(status().isNotFound());
        assertThat(calls).as("no consulta a MyAnimeList por quien no compartió").hasValue(0);
    }

    @Test
    void sharedProfileIsPublicWithoutPrivateData() throws Exception {
        share(true);
        mvc.perform(get("/api/v1/profiles/GRASO")).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("Graso"))
                .andExpect(jsonPath("$.picture").value("https://cdn.myanimelist.net/7.jpg"))
                .andExpect(jsonPath("$.list.statistics.numCompleted").value(1))
                .andExpect(jsonPath("$.list.topRated[0].title").value("Naruto"))
                .andExpect(jsonPath("$.games").isEmpty())
                .andExpect(jsonPath("$.malUserId").doesNotExist());
        mvc.perform(get("/api/v1/profiles/graso")).andExpect(status().isOk());
        assertThat(calls).hasValue(1);
    }

    @Test
    void turningItOffCutsItAtOnce() throws Exception {
        share(true);
        mvc.perform(get("/api/v1/profiles/graso")).andExpect(status().isOk());
        mvc.perform(delete("/api/v1/profile").cookie(TOKEN)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/profiles/graso")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/profile").cookie(TOKEN)).andExpect(status().isNoContent());
    }

    @Test
    void gamesCountOnlyFinishedPlaysAndCanBeHidden() throws Exception {
        var player = account(7, "Graso");
        play(player, challenge(GameType.ANIDLE, TODAY, "{}"), 900, true);
        play(player, challenge(GameType.ANIDLE, TODAY.minusDays(1), "{}"), 400, true);
        play(player, challenge(GameType.SCENE, TODAY, "{}"), 5000, false);
        share(true);
        mvc.perform(get("/api/v1/profiles/graso"))
                .andExpect(jsonPath("$.games.streak").value(2))
                .andExpect(jsonPath("$.games.results.length()").value(1))
                .andExpect(jsonPath("$.games.results[0].game").value("anidle"))
                .andExpect(jsonPath("$.games.results[0].played").value(2))
                .andExpect(jsonPath("$.games.results[0].best").value(900));
        share(false);
        mvc.perform(get("/api/v1/profiles/graso")).andExpect(jsonPath("$.games").isEmpty());
    }

    @Test
    void aPrivateListIsToldApartFromAFailure() throws Exception {
        share(true);
        malStatus = HttpStatus.FORBIDDEN;
        mvc.perform(get("/api/v1/profiles/graso")).andExpect(status().isOk()).andExpect(jsonPath("$.list").isEmpty());
        malStatus = HttpStatus.BAD_GATEWAY;
        mvc.perform(get("/api/v1/profiles/graso")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void aRenamedOwnerMovesAndAReusedNameChangesHands() throws Exception {
        share(true);
        malUser("t2", 7, "Nuevo");
        mvc.perform(get("/api/v1/profile").cookie(new Cookie("access_token", "t2"))).andExpect(jsonPath("$.enabled").value(true));
        mvc.perform(get("/api/v1/profiles/nuevo")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/profiles/graso")).andExpect(status().isNotFound());

        malUser("t3", 8, "nuevo");
        mvc.perform(put("/api/v1/profile").cookie(new Cookie("access_token", "t3"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"showGames\":true}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/profiles/nuevo")).andExpect(jsonPath("$.username").value("nuevo"));
        mvc.perform(get("/api/v1/profile").cookie(new Cookie("access_token", "t2"))).andExpect(jsonPath("$.enabled").value(false));
    }

    @Test
    void settingsNeedASession() throws Exception {
        mvc.perform(get("/api/v1/profile")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/profile").contentType(MediaType.APPLICATION_JSON).content("{\"showGames\":true}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/profile")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/profile").cookie(TOKEN).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    private org.springframework.test.web.servlet.ResultActions save(String body) throws Exception {
        return mvc.perform(put("/api/v1/profile").cookie(TOKEN).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void favoritesShowAtOnceAndSurviveOtherChanges() throws Exception {
        share(true);
        mvc.perform(get("/api/v1/profiles/graso")).andExpect(jsonPath("$.list.favorites").isEmpty());

        save("{\"showGames\":true,\"favorites\":[20,20,99]}").andExpect(status().isOk())
                .andExpect(jsonPath("$.favorites", org.hamcrest.Matchers.contains(20, 99)));
        mvc.perform(get("/api/v1/profiles/graso")).andExpect(jsonPath("$.list.favorites.length()").value(1))
                .andExpect(jsonPath("$.list.favorites[0].title").value("Naruto"));

        share(false);
        mvc.perform(get("/api/v1/profile").cookie(TOKEN)).andExpect(jsonPath("$.favorites", org.hamcrest.Matchers.contains(20, 99)));

        save("{\"showGames\":true,\"favorites\":[]}").andExpect(jsonPath("$.favorites").isEmpty());
        mvc.perform(get("/api/v1/profiles/graso")).andExpect(jsonPath("$.list.favorites").isEmpty());
    }

    @Test
    void rejectsTooManyOrInvalidFavorites() throws Exception {
        save("{\"showGames\":true,\"favorites\":[1,2,3,4,5,6,7]}").andExpect(status().isBadRequest());
        save("{\"showGames\":true,\"favorites\":[0]}").andExpect(status().isBadRequest());
        save("{\"showGames\":true,\"favorites\":[null]}").andExpect(status().isBadRequest());
    }
}

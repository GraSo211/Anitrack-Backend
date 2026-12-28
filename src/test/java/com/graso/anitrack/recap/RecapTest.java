package com.graso.anitrack.recap;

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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RecapTest extends GameIntegrationTest {

    private static final Cookie TOKEN = new Cookie("access_token", "t");
    private static final String ENTRY = """
            {"node":{"id":%d,"title":"A%d","genres":[{"name":"Drama"}],"studios":[{"name":"Bones"}],"num_episodes":12,
             "average_episode_duration":1500,"nsfw":"white","mean":8.1,"start_season":{"year":%d,"season":"fall"}},
             "list_status":{"status":"completed","score":8,"num_episodes_watched":12%s,"updated_at":"2026-05-01T00:00:00+00:00"}}""";

    @Autowired private WebApplicationContext context;
    @MockitoBean(name = "myAnimeListWebClientSecondVersion") private WebClient myAnimeList;

    @MockitoBean private com.graso.anitrack.game.media.MediaService mediaService;

    private MockMvc mvc;
    private ClientRequest sent;
    private HttpStatus malStatus = HttpStatus.OK;
    private String list;

    private static String entry(int id, int premiere, String finishDate) {
        return ENTRY.formatted(id, id, premiere, finishDate == null ? "" : ",\"finish_date\":\"" + finishDate + "\"");
    }

    @BeforeEach
    void setUp() {
        jdbc.execute("delete from recap_choice");
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        list = entry(1, 2026, null) + "," + entry(2, 2026, null) + "," + entry(3, 2010, null);
        WebClient mal = WebClient.builder().baseUrl("https://mal.test").exchangeFunction(request -> {
            sent = request;
            return Mono.just(ClientResponse.create(malStatus).header(HttpHeaders.CONTENT_TYPE, "application/json")
                    .body("{\"data\":[" + list + "]}").build());
        }).build();
        when(myAnimeList.get()).thenAnswer(call -> mal.get());
        malUser("t", 7, "Graso");
    }

    private ResultActions read() throws Exception {
        return mvc.perform(get("/api/v1/recap/2026").cookie(TOKEN));
    }

    private ResultActions save(String ids) throws Exception {
        return mvc.perform(put("/api/v1/recap/2026").cookie(TOKEN).contentType(MediaType.APPLICATION_JSON)
                .content("{\"animeIds\":" + ids + "}"));
    }

    @Test
    void itIsMadeWithoutAskingAnything() throws Exception {
        read().andExpect(status().isOk()).andExpect(jsonPath("$.username").value("Graso"))
                .andExpect(jsonPath("$.recap.animes").value(2))
                .andExpect(jsonPath("$.options[?(@.id==1)].reason").value("SURE"))
                .andExpect(jsonPath("$.options[?(@.id==1)].selected").value(true))
                .andExpect(jsonPath("$.options[?(@.id==3)].reason").value("MAYBE"))
                .andExpect(jsonPath("$.options[?(@.id==3)].selected").value(false));
        assertThat(sent.headers().getFirst(HttpHeaders.AUTHORIZATION)).as("sirve con la lista privada").isEqualTo("Bearer t");
        assertThat(sent.url().getPath()).isEqualTo("/v2/users/@me/animelist");
    }

    @Test
    void theChoiceIsKeptAndNewFinishedAnimeJoinIt() throws Exception {
        save("[2,3,999]").andExpect(status().isOk()).andExpect(jsonPath("$.recap.animes").value(2)).andExpect(jsonPath("$.recap.games").isEmpty());

        list += "," + entry(4, 2015, "2026-12-30");
        read().andExpect(jsonPath("$.recap.animes").value(3))
                .andExpect(jsonPath("$.options[?(@.selected==true)]", hasSize(3)))
                .andExpect(jsonPath("$.options[?(@.id==1)].selected").value(false));

        save("[1]").andExpect(jsonPath("$.recap.animes").value(1));
        read().andExpect(jsonPath("$.recap.animes").value(1));
    }

    @Test
    void eachAccountHasItsOwnChoice() throws Exception {
        save("[1]").andExpect(status().isOk());
        malUser("t2", 8, "Otro");
        mvc.perform(get("/api/v1/recap/2026").cookie(new Cookie("access_token", "t2"))).andExpect(jsonPath("$.recap.animes").value(2));
    }

    @Test
    void gamesOfTheYearJoinTheRecap() throws Exception {
        var player = account(7, "Graso");
        play(player, challenge(GameType.ANIDLE, TODAY.minusDays(5), "{}"), 9000, true);
        play(player, challenge(GameType.ANIDLE, TODAY.minusDays(4), "{}"), 0, true);
        challenge(GameType.ANIDLE, TODAY.minusDays(3), "{}");
        play(player, challenge(GameType.ANIDLE, TODAY.minusDays(1), "{}"), 5000, true);
        play(player, challenge(GameType.SCENE, TODAY, "{}"), 700, false);
        play(player, challenge(GameType.SCENE, LocalDate.of(2025, 12, 31), "{}"), 700, true);

        save("[1]").andExpect(jsonPath("$.recap.games.played").value(3))
                .andExpect(jsonPath("$.recap.games.bestStreak").value(2))
                .andExpect(jsonPath("$.recap.games.anidlesSolved").value(2))
                .andExpect(jsonPath("$.recap.games.favorite").value("anidle"));
    }

    @Test
    void opensInDecemberAndStaysOpen() throws Exception {
        clock.now = Instant.parse("2026-12-01T02:59:00Z");
        read().andExpect(status().isNotFound());
        clock.now = Instant.parse("2026-12-01T03:00:00Z");
        read().andExpect(status().isOk());
        clock.now = Instant.parse("2027-06-01T03:00:00Z");
        read().andExpect(status().isOk());
        for (String year : new String[]{"2025", "2027"}) {
            mvc.perform(get("/api/v1/recap/" + year).cookie(TOKEN)).andExpect(status().isNotFound());
        }
    }

    @Test
    void needsASessionAndTellsWhenMyAnimeListFails() throws Exception {
        mvc.perform(get("/api/v1/recap/2026")).andExpect(status().isUnauthorized());
        malStatus = HttpStatus.BAD_GATEWAY;
        read().andExpect(status().isServiceUnavailable());
        malStatus = HttpStatus.UNAUTHORIZED;
        read().andExpect(status().isUnauthorized());
        save("[0]").andExpect(status().isBadRequest());
        save("null").andExpect(status().isBadRequest());
    }

    @Test
    void withoutAnimeOfTheYearThereIsNoRecap() throws Exception {
        list = entry(3, 2010, null);
        read().andExpect(status().isOk()).andExpect(jsonPath("$.recap").isEmpty()).andExpect(jsonPath("$.options", hasSize(1)));
    }

    @Test
    void musicComesFromTheOpeningsAndIsAskedOnce() throws Exception {
        when(animeThemesClient.findFirstOpenings(java.util.List.of(501, 502), com.graso.anitrack.game.media.MediaService.MAX_BYTES))
                .thenReturn(java.util.Map.of(501, new com.graso.anitrack.game.material.AnimeThemesClient.Opening("Tank!", "SEATBELTS", "https://a.animethemes.moe/x.ogg", null)));
        java.util.UUID clip = java.util.UUID.randomUUID();
        when(mediaService.sharedClip("https://a.animethemes.moe/x.ogg", 40)).thenReturn(clip);
        String first = music("501,502").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].anilistId").value(501)).andExpect(jsonPath("$[0].song").value("Tank!"))
                .andExpect(jsonPath("$[0].token").value(clip.toString())).andReturn().getResponse().getContentAsString();
        assertThat(music("501,502").andReturn().getResponse().getContentAsString()).isEqualTo(first);
        org.mockito.Mockito.verify(mediaService, org.mockito.Mockito.times(2)).prepare(java.util.List.of(clip));
        org.mockito.Mockito.verify(animeThemesClient, org.mockito.Mockito.times(1)).findFirstOpenings(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void musicNeedsASessionAndMayFail() throws Exception {
        mvc.perform(get("/api/v1/recap/music?ids=1")).andExpect(status().isUnauthorized());
        music("1,2,3,4,5,6,7,8,9,10,11,12,13").andExpect(status().isBadRequest());
        when(animeThemesClient.findFirstOpenings(java.util.List.of(601), com.graso.anitrack.game.media.MediaService.MAX_BYTES)).thenThrow(new IllegalStateException());
        music("601").andExpect(status().isServiceUnavailable());
    }

    private ResultActions music(String ids) throws Exception {
        return mvc.perform(get("/api/v1/recap/music?ids=" + ids).cookie(TOKEN));
    }
}

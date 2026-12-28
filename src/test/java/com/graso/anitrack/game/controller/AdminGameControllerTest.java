package com.graso.anitrack.game.controller;

import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.GameIntegrationTest;
import com.graso.anitrack.game.challenge.ChallengeService;
import com.graso.anitrack.game.model.*;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminGameControllerTest extends GameIntegrationTest {

    private static final String API = "/api/v1/admin/games";
    private static final LocalDate TOMORROW = TODAY.plusDays(1);
    @Autowired WebApplicationContext context;
    @Autowired ChallengeService challengeService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        malUser("admin", 1, "graso");
        malUser("user", 2, "otro");
        catalogRepository.saveAll(IntStream.rangeClosed(1, 6).mapToObj(i -> GameFixtures.anime(i, i).build()).toList());
        catalogService.invalidate();
    }

    private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder request) {
        return request.cookie(new Cookie("access_token", token)).contentType(MediaType.APPLICATION_JSON);
    }

    private GameMaterial anidle(int animeId) {
        return materialRepository.save(new GameMaterial(GameType.ANIDLE, animeId, MaterialStatus.APPROVED, "{\"animeId\":" + animeId + "}"));
    }

    private ChallengeRound onlyRound(LocalDate day) {
        return challengeRepository.findByGameTypeAndDay(GameType.ANIDLE, day).orElseThrow().getRounds().get(0);
    }

    @Test
    void onlyAdminsGetIn() throws Exception {
        String id = UUID.randomUUID().toString();
        for (MockHttpServletRequestBuilder request : List.of(
                get(API + "/materials").param("game", "escena"), get(API + "/stock"), get(API + "/challenges").param("day", "hoy"),
                patch(API + "/materials/" + id).content("{\"status\":\"APPROVED\"}"), post(API + "/challenges/" + id + "/replace"))) {
            mvc.perform(as("user", request)).andExpect(status().isForbidden());
        }
        mvc.perform(get(API + "/stock")).andExpect(status().isUnauthorized());
    }

    @Test
    void listsAndReviewsMaterial() throws Exception {
        String frames = IntStream.range(0, 4).mapToObj(i -> "\"" + UUID.randomUUID() + "\"").toList().toString();
        catalogRepository.save(GameFixtures.anime(60, 60).build());
        catalogService.invalidate();
        GameMaterial scene = materialRepository.save(new GameMaterial(GameType.SCENE, 60, MaterialStatus.PENDING,
                "{\"animeId\":60,\"frames\":" + frames + "}"));

        mvc.perform(as("admin", get(API + "/materials").param("game", "escena").param("status", "PENDING")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].anime.id").value(60)).andExpect(jsonPath("$.items[0].difficulty").value("EASY"))
                .andExpect(jsonPath("$.items[0].preview.images", hasSize(4)));
        mvc.perform(as("admin", patch(API + "/materials/" + scene.getId()).content("{\"status\":\"APPROVED\"}"))).andExpect(status().isNoContent());
        assertThat(materialRepository.findById(scene.getId()).orElseThrow().getStatus()).isEqualTo(MaterialStatus.APPROVED);
        mvc.perform(as("admin", patch(API + "/materials/" + scene.getId()).content("{}"))).andExpect(status().isBadRequest());
        mvc.perform(as("admin", patch(API + "/materials/" + UUID.randomUUID()).content("{\"status\":\"APPROVED\"}"))).andExpect(status().isBadRequest());
    }

    @Test
    void discardingDoesNotTouchTodaysChallenge() throws Exception {
        GameMaterial material = anidle(1);
        challengeService.getOrCreate(GameType.ANIDLE, TODAY);
        mvc.perform(as("admin", patch(API + "/materials/" + material.getId()).content("{\"status\":\"DISCARDED\"}"))).andExpect(status().isNoContent());
        assertThat(onlyRound(TODAY).getPayload()).isEqualTo("{\"animeId\":1}");
    }

    @Test
    void discardingRemovesItFromTomorrowsChallenge() throws Exception {
        GameMaterial material = anidle(1);
        challengeService.getOrCreate(GameType.ANIDLE, TOMORROW);
        String discard = "{\"status\":\"DISCARDED\"}";
        // sin reemplazo posible no se descarta: el reto quedaría con material malo sin que nadie lo sepa
        mvc.perform(as("admin", patch(API + "/materials/" + material.getId()).content(discard))).andExpect(status().isConflict());
        assertThat(materialRepository.findById(material.getId()).orElseThrow().getStatus()).isEqualTo(MaterialStatus.APPROVED);

        anidle(2);
        mvc.perform(as("admin", patch(API + "/materials/" + material.getId()).content(discard))).andExpect(status().isNoContent());
        assertThat(onlyRound(TOMORROW).getPayload()).isEqualTo("{\"animeId\":2}");
        assertThat(materialRepository.findById(material.getId()).orElseThrow().getStatus()).isEqualTo(MaterialStatus.DISCARDED);
    }

    @Test
    void replacesOnlyFutureRounds() throws Exception {
        anidle(1);
        challengeService.getOrCreate(GameType.ANIDLE, TOMORROW);
        anidle(2);
        ChallengeRound before = onlyRound(TOMORROW);

        mvc.perform(as("admin", post(API + "/challenges/" + before.getId() + "/replace"))).andExpect(status().isNoContent());

        assertThat(onlyRound(TOMORROW)).returns("{\"animeId\":2}", ChallengeRound::getPayload).returns(before.getDifficulty(), ChallengeRound::getDifficulty);
        assertThat(materialRepository.findByLastUsedOn(TOMORROW)).extracting(GameMaterial::getAnilistId).containsExactly(2);

        challengeService.getOrCreate(GameType.ANIDLE, TODAY);
        mvc.perform(as("admin", post(API + "/challenges/" + onlyRound(TODAY).getId() + "/replace"))).andExpect(status().isConflict());
    }

    @Test
    void replacingWithoutAlternativesKeepsTheRound() throws Exception {
        anidle(1);
        challengeService.getOrCreate(GameType.ANIDLE, TOMORROW);
        mvc.perform(as("admin", post(API + "/challenges/" + onlyRound(TOMORROW).getId() + "/replace"))).andExpect(status().isConflict());
        assertThat(onlyRound(TOMORROW).getPayload()).isEqualTo("{\"animeId\":1}");
    }

    @Test
    void stockIsTheScarcestDifficulty() throws Exception {
        // Escena usa por día 1 fácil, 2 medias y 2 difíciles
        catalogRepository.deleteAll();
        catalogRepository.saveAll(IntStream.rangeClosed(10, 60).mapToObj(i -> GameFixtures.anime(i, i * 10).build()).toList());
        catalogService.invalidate();
        catalogRepository.findAll().forEach(a -> materialRepository.save(new GameMaterial(GameType.SCENE, a.getAnilistId(), MaterialStatus.APPROVED, "{}")));
        var byDifficulty = catalogRepository.findAll().stream().collect(java.util.stream.Collectors.groupingBy(
                a -> Difficulty.ofScene(a.getPopularityRank()), java.util.stream.Collectors.counting()));
        long expected = Math.min(Math.min(byDifficulty.get(Difficulty.EASY), byDifficulty.get(Difficulty.MEDIUM) / 2), byDifficulty.get(Difficulty.HARD) / 2);
        assertThat(expected).isPositive();

        mvc.perform(as("admin", get(API + "/stock"))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.game=='escena')].daysLeft").value((int) expected))
                .andExpect(jsonPath("$[?(@.game=='personajes')].daysLeft").value(0));

        materialRepository.findAll().forEach(m -> { m.markUsed(TODAY.minusDays(5)); materialRepository.save(m); });
        mvc.perform(as("admin", get(API + "/stock"))).andExpect(jsonPath("$[?(@.game=='escena')].daysLeft").value(0));
    }

    @Test
    void showsChallengesWithTheirAnswers() throws Exception {
        anidle(3);
        challengeService.getOrCreate(GameType.ANIDLE, TOMORROW);
        mvc.perform(as("admin", get(API + "/challenges").param("day", "manana"))).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].game").value("anidle"))
                .andExpect(jsonPath("$[0].rounds[0].automatic").value(false)).andExpect(jsonPath("$[0].rounds[0].replaceable").value(true))
                .andExpect(jsonPath("$[0].rounds[0].solution.anime.id").value(3));
        mvc.perform(as("admin", get(API + "/challenges").param("day", "ayer"))).andExpect(status().isBadRequest());
    }
}

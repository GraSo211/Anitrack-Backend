package com.graso.anitrack.game;

import com.graso.anitrack.anime.client.anilist.AniListClient;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.material.AnimeThemesClient;
import com.graso.anitrack.game.model.*;
import com.graso.anitrack.game.repository.*;
import com.graso.anitrack.user.client.myanimelist.MyAnimeListUserClient;
import com.graso.anitrack.user.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;

/** Contexto real con H2, reloj controlable y clientes externos simulados. */
@SpringBootTest
@Import(GameIntegrationTest.TestClock.class)
public abstract class GameIntegrationTest {

    /** 25/12/2026 12:00 en Argentina. */
    protected static final Instant NOON = Instant.parse("2026-12-25T15:00:00Z");
    protected static final LocalDate TODAY = LocalDate.of(2026, 12, 25);

    public static class MutableClock extends Clock {
        public volatile Instant now = NOON;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @TestConfiguration
    static class TestClock {
        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock();
        }
    }

    @Autowired protected MutableClock clock;
    @Autowired protected CatalogAnimeRepository catalogRepository;
    @Autowired protected CatalogService catalogService;
    @Autowired protected GamePlayerRepository playerRepository;
    @Autowired protected DailyChallengeRepository challengeRepository;
    @Autowired protected GamePlayRepository playRepository;
    @Autowired protected GameMaterialRepository materialRepository;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected CacheManager cacheManager;
    @Autowired protected GameClock gameClock;
    @MockitoBean protected AniListClient aniListClient;
    @MockitoBean protected AnimeThemesClient animeThemesClient;
    @MockitoBean protected MyAnimeListUserClient malUserClient;

    @BeforeEach
    void cleanGames() {
        clock.now = NOON;
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
        for (String table : List.of("game_attempt", "game_play", "game_challenge_round", "game_daily_challenge",
                "game_player", "game_catalog_anime", "game_material", "game_media_asset")) {
            jdbc.execute("delete from " + table);
        }
        catalogService.invalidate();
    }

    protected void malUser(String token, int id, String name) {
        when(malUserClient.getMyUser(token)).thenReturn(User.builder().id(id).name(name).picture("https://cdn.myanimelist.net/" + id + ".jpg").build());
    }

    protected DailyChallenge challenge(GameType type, LocalDate day, String... payloads) {
        DailyChallenge challenge = new DailyChallenge(type, day);
        for (String payload : payloads) {
            challenge.addRound(Difficulty.EASY, false, payload);
        }
        return challengeRepository.save(challenge);
    }

    protected GamePlay play(GamePlayer player, DailyChallenge challenge, int score, boolean finished) {
        GamePlay play = new GamePlay(player, challenge, clock.now);
        play.addScore(score);
        if (finished) {
            play.finish(clock.now);
        }
        return playRepository.save(play);
    }

    protected GamePlayer guest() {
        return playerRepository.save(GamePlayer.guest(UUID.randomUUID()));
    }

    protected GamePlayer account(int malId, String name) {
        return playerRepository.save(GamePlayer.account(malId, name, null));
    }
}

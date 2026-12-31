package com.graso.anitrack.game;

import com.graso.anitrack.anime.model.CatalogEntry;
import com.graso.anitrack.game.catalog.CatalogRefresher;
import com.graso.anitrack.game.catalog.GameSeed;
import com.graso.anitrack.game.challenge.ChallengeService;
import com.graso.anitrack.game.material.MaterialService;
import com.graso.anitrack.game.media.MediaService;
import com.graso.anitrack.game.model.CatalogAnime;
import com.graso.anitrack.game.model.Difficulty;
import com.graso.anitrack.game.model.GameType;
import com.graso.anitrack.game.play.PlayCloser;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.scheduling.annotation.Scheduled;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Primer arranque, con la base vacía. */
class FirstLoadTest extends GameIntegrationTest {

    @Autowired ChallengeService challenges;
    @Autowired CatalogRefresher refresher;
    @Autowired TransactionTemplate transactions;

    @Test
    void aVisitBeforeTheCatalogLoadsDoesNotBlockTheDay() {
        assertThat(challenges.getOrCreate(GameType.ANIDLE, TODAY).isAvailable()).isFalse();

        catalogRepository.saveAll(java.util.stream.IntStream.rangeClosed(1, 300).mapToObj(i -> GameFixtures.anime(i, i).build()).toList());
        catalogService.invalidate();

        assertThat(challenges.getOrCreate(GameType.ANIDLE, TODAY).isAvailable()).isTrue();
    }

    @Test
    void retriesAPageThatFailsOnce() {
        when(aniListClient.findCatalogPage(anyInt())).thenAnswer(i -> List.of(entry(i.getArgument(0))));
        when(aniListClient.findCatalogPage(2)).thenThrow(new IllegalStateException("caído")).thenAnswer(i -> List.of(entry(2)));

        refresher.refresh();

        assertThat(catalogRepository.count()).isEqualTo(20);
    }

    @Test
    void todaysGamesComeBeforeTheBulkOfTheMaterialAndFailuresRetrySoon() throws Exception {
        CatalogRefresher catalog = mock(CatalogRefresher.class);
        MaterialService material = mock(MaterialService.class);
        ChallengeService builder = mock(ChallengeService.class);
        when(catalog.isEmpty()).thenReturn(true, false);

        new GameScheduler(catalog, material, builder, mock(PlayCloser.class), mock(MediaService.class), challengeRepository, gameClock).prepareToday();

        InOrder order = inOrder(catalog, builder, material);
        order.verify(catalog).loadSeed();
        order.verify(builder).getOrCreate(GameType.ANIDLE, TODAY);
        order.verify(material, atLeastOnce()).collect(any(), anyInt(), anyLong());
        assertThat(GameScheduler.class.getMethod("prepareToday").getAnnotation(Scheduled.class).fixedDelay()).isLessThanOrEqualTo(300_000);
    }

    /** AniList limita por IP: en un alojamiento compartido puede rechazar todo. */
    @Test
    void includedDataIsEnoughToStartWithoutAniList() {
        GameSeed seed = new GameSeed(true);
        assertThat(seed.catalog()).hasSize(1000).allMatch(a -> a.title() != null);
        List<Integer> playable = seed.catalog().stream().filter(a -> Difficulty.of(a.getPopularityRank()) != null)
                .map(CatalogAnime::getAnilistId).toList();
        assertThat(playable).allMatch(id -> seed.characters(id).isPresent() && seed.episodes(id).isPresent());

        new CatalogRefresher(aniListClient, seed, catalogRepository, catalogService, transactions).loadSeed();

        assertThat(catalogService.isEmpty()).isFalse();
        for (Difficulty difficulty : Difficulty.values()) {
            assertThat(catalogService.byDifficulty(GameType.SCENE, difficulty)).isNotEmpty()
                    .allMatch(a -> seed.episodes(a.getAnilistId()).isPresent());
            assertThat(catalogService.byDifficulty(GameType.CHARACTERS, difficulty)).isNotEmpty()
                    .allMatch(a -> seed.characters(a.getAnilistId()).isPresent());
        }
        verifyNoInteractions(aniListClient);
    }

    private static CatalogEntry entry(int id) {
        return new CatalogEntry(id, id, "R" + id, null, List.of(), List.of("Action"), List.of(), 2020, 12, 80,
                "FALL", "TV", "MANGA", "MAPPA", false, List.of());
    }
}

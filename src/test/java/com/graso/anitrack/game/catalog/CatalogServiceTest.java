package com.graso.anitrack.game.catalog;

import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.model.CatalogAnime;
import com.graso.anitrack.game.model.Difficulty;
import com.graso.anitrack.game.model.GameType;
import com.graso.anitrack.game.repository.CatalogAnimeRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class CatalogServiceTest {

    private final CatalogAnimeRepository repository = mock(CatalogAnimeRepository.class);
    private final CatalogService service = new CatalogService(repository);

    @Test
    void searchMatchesSynonymsWithoutAccents() {
        when(repository.findAllByOrderByPopularityRankAsc()).thenReturn(List.of(
                GameFixtures.anime(16498, 1).romaji("Shingeki no Kyojin").english("Attack on Titan").synonyms(List.of("AoT")).build(),
                GameFixtures.anime(5, 2).romaji("Pokémon").english(null).build()));

        assertThat(service.search("shingeki", 8)).extracting(CatalogOption::id).containsExactly(16498);
        assertThat(service.search("attack on", 8)).extracting(CatalogOption::id).containsExactly(16498);
        assertThat(service.search("aot", 8)).extracting(CatalogOption::id).containsExactly(16498);
        assertThat(service.search("pokemon", 8)).extracting(CatalogOption::id).containsExactly(5);
        assertThat(service.search("p", 8)).isEmpty();
        assertThat(service.search(null, 8)).isEmpty();
    }

    @Test
    void prefixMatchesGoFirstThenPopularity() {
        when(repository.findAllByOrderByPopularityRankAsc()).thenReturn(List.of(
                GameFixtures.anime(1, 1).romaji("My Note").english(null).build(),
                GameFixtures.anime(2, 2).romaji("Note B").english(null).build(),
                GameFixtures.anime(3, 3).romaji("Note A").english(null).build()));

        assertThat(service.search("note", 2)).extracting(CatalogOption::id).containsExactly(2, 3);
    }

    @Test
    void difficultyBoundaries() {
        assertThat(Difficulty.of(1)).isEqualTo(Difficulty.EASY);
        assertThat(Difficulty.of(50)).isEqualTo(Difficulty.EASY);
        assertThat(Difficulty.of(51)).isEqualTo(Difficulty.MEDIUM);
        assertThat(Difficulty.of(150)).isEqualTo(Difficulty.MEDIUM);
        assertThat(Difficulty.of(151)).isEqualTo(Difficulty.HARD);
        assertThat(Difficulty.of(300)).isEqualTo(Difficulty.HARD);
        assertThat(Difficulty.of(301)).isNull();
    }

    @Test
    void gamesExceptAnidleLeaveOutTheBestKnownFranchises() {
        when(repository.findAllByOrderByPopularityRankAsc()).thenReturn(List.of(
                GameFixtures.anime(1, 50).franchiseId(1).build(),
                GameFixtures.anime(2, 51).build(),
                GameFixtures.anime(3, 150).franchiseId(3).build(),
                GameFixtures.anime(4, 151).build(),
                GameFixtures.anime(5, 200).franchiseId(1).build(), // otra temporada de una serie muy conocida
                GameFixtures.anime(6, 300).build(),
                GameFixtures.anime(7, 301).build(),
                GameFixtures.anime(8, 400).franchiseId(3).build(),
                GameFixtures.anime(9, 600).build(),
                GameFixtures.anime(10, 601).build()));

        assertThat(service.byDifficulty(GameType.SCENE, Difficulty.EASY)).extracting(CatalogAnime::getAnilistId).containsExactly(2, 3, 8);
        assertThat(service.byDifficulty(GameType.SCENE, Difficulty.MEDIUM)).extracting(CatalogAnime::getAnilistId).containsExactly(4, 6);
        assertThat(service.byDifficulty(GameType.SCENE, Difficulty.HARD)).extracting(CatalogAnime::getAnilistId).containsExactly(7, 9);
        for (GameType type : List.of(GameType.OPENING, GameType.CHARACTERS)) {
            for (Difficulty difficulty : Difficulty.values()) {
                assertThat(service.byDifficulty(type, difficulty)).isEqualTo(service.byDifficulty(GameType.SCENE, difficulty));
            }
        }
        assertThat(service.byDifficulty(GameType.ANIDLE, Difficulty.HARD)).extracting(CatalogAnime::getAnilistId).containsExactly(4, 5, 6);
    }

    @Test
    void comparesFranchises() {
        when(repository.findAllByOrderByPopularityRankAsc()).thenReturn(List.of(
                GameFixtures.anime(1, 1).franchiseId(1).build(),
                GameFixtures.anime(2, 2).franchiseId(1).build(),
                GameFixtures.anime(3, 3).franchiseId(3).build()));

        assertThat(service.sameFranchise(1, 2)).isTrue();
        assertThat(service.sameFranchise(1, 3)).isFalse();
        assertThat(service.sameFranchise(1, 999)).isFalse();
    }
}

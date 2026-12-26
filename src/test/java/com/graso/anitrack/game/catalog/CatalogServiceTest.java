package com.graso.anitrack.game.catalog;

import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.model.Difficulty;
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

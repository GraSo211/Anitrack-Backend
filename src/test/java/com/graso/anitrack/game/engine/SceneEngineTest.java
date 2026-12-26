package com.graso.anitrack.game.engine;

import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.repository.CatalogAnimeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SceneEngineTest {

    private final CatalogAnimeRepository repository = mock(CatalogAnimeRepository.class);
    private final SceneEngine engine = new SceneEngine(new CatalogService(repository));
    private final List<UUID> frames = Stream.generate(UUID::randomUUID).limit(4).toList();
    private final String payload = GameJson.write(new SceneEngine.Payload(100, frames));

    @BeforeEach
    void catalog() {
        when(repository.findAllByOrderByPopularityRankAsc()).thenReturn(List.of(
                GameFixtures.anime(100, 1).romaji("Attack on Titan 2").english("Secreto").year(2017).build(),
                GameFixtures.anime(101, 2).franchiseId(100).build(),
                GameFixtures.anime(1, 3).build(), GameFixtures.anime(2, 4).build(),
                GameFixtures.anime(3, 5).build(), GameFixtures.anime(4, 6).build()));
    }

    private RoundState at(int level) {
        RoundState state = RoundState.initial();
        for (int i = 0; i < level; i++) {
            state = engine.submit(payload, state, Submission.askClue()).state();
        }
        return state;
    }

    private RoundState guess(RoundState state, int id) {
        return engine.submit(payload, state, Submission.anime(id)).state();
    }

    private SceneEngine.View view(RoundState state) {
        return (SceneEngine.View) engine.view(payload, state);
    }

    @ParameterizedTest
    @CsvSource({"0,2000", "1,1500", "2,1000", "3,500"})
    void eachLevelIsWorthLess(int level, int points) {
        assertThat(view(at(level)).pointsAvailable()).isEqualTo(points);
        assertThat(guess(at(level), 100)).returns(points, RoundState::points).returns(true, RoundState::closed);
    }

    @Test
    void failingAdvancesLikeAClueAndTheLastFailureCloses() {
        RoundState state = guess(guess(guess(RoundState.initial(), 1), 2), 3);
        assertThat(state).returns(3, RoundState::level).returns(false, RoundState::closed);
        assertThat(guess(state, 4)).returns(0, RoundState::points).returns(true, RoundState::closed);
        assertThatThrownBy(() -> engine.submit(payload, state, Submission.askClue())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> guess(state, 1)).hasMessage("Ya probaste ese anime");
    }

    @Test
    void anotherSeasonCounts() {
        assertThat(engine.submit(payload, RoundState.initial(), Submission.anime(101)).correct()).isTrue();
    }

    @Test
    void revealsMoreOnEachLevel() {
        assertThat(view(at(0))).returns(null, SceneEngine.View::year).returns(null, SceneEngine.View::titleMask);
        assertThat(view(at(0)).frames()).containsExactly(frames.get(0));
        assertThat(view(at(0)).genres()).isEmpty();
        assertThat(view(at(1)).frames()).hasSize(2);
        assertThat(view(at(1)).year()).isNull();
        assertThat(view(at(2))).returns(2017, SceneEngine.View::year).returns(null, SceneEngine.View::titleMask);
        assertThat(view(at(2)).genres()).containsExactly("Action", "Drama");
        assertThat(view(at(3)).frames()).hasSize(4);
        assertThat(view(at(3)).titleMask()).isEqualTo("A_____ o_ T____ 2");
        assertThat(GameJson.write(view(at(3)))).doesNotContain("Attack", "Secreto", "animeId");
    }

    @ParameterizedTest
    @CsvSource({"Attack on Titan 2, A_____ o_ T____ 2", "Re:Zero, R_:Z___", "Kimi no Na wa., K___ n_ N_ w_."})
    void masksTitles(String title, String mask) {
        assertThat(TitleMask.mask(title)).isEqualTo(mask);
    }
}

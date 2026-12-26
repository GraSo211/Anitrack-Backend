package com.graso.anitrack.game.engine;

import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.engine.AnidleEngine.Cell;
import com.graso.anitrack.game.engine.AnidleEngine.Direction;
import com.graso.anitrack.game.engine.AnidleEngine.Match;
import com.graso.anitrack.game.model.CatalogAnime;
import com.graso.anitrack.game.repository.CatalogAnimeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AnidleEngineTest {

    private static final String PAYLOAD = "{\"animeId\":100}";
    private final CatalogAnimeRepository repository = mock(CatalogAnimeRepository.class);
    private final AnidleEngine engine = new AnidleEngine(new CatalogService(repository));

    @BeforeEach
    void catalog() {
        List<CatalogAnime> animes = new ArrayList<>();
        animes.add(GameFixtures.anime(100, 1).romaji("Secreto").english("Hidden").franchiseId(100).year(2013).build());
        animes.add(GameFixtures.anime(101, 2).franchiseId(100).genres(List.of("Drama", "Action")).year(2010).episodes(30).build());
        animes.add(GameFixtures.anime(102, 3).genres(List.of("Action", "Comedy")).year(2020).score(null).studio(null).build());
        animes.add(GameFixtures.anime(103, 4).genres(List.of("Horror")).build());
        for (int i = 1; i <= 12; i++) {
            animes.add(GameFixtures.anime(i, 10 + i).build());
        }
        when(repository.findAllByOrderByPopularityRankAsc()).thenReturn(animes);
    }

    private RoundState guess(RoundState state, int id) {
        return engine.submit(PAYLOAD, state, Submission.anime(id)).state();
    }

    private RoundState failures(int count) {
        RoundState state = RoundState.initial();
        for (int i = 1; i <= count; i++) {
            state = guess(state, i);
        }
        return state;
    }

    private Cell cell(int guessId, String key) {
        var view = (AnidleEngine.View) engine.view(PAYLOAD, guess(RoundState.initial(), guessId));
        return view.guesses().get(0).cells().stream().filter(c -> c.key().equals(key)).findFirst().orElseThrow();
    }

    @Test
    void eachFailureCostsAThousandPoints() {
        assertThat(guess(RoundState.initial(), 100)).returns(10_000, RoundState::points).returns(true, RoundState::closed);
        assertThat(guess(failures(1), 100).points()).isEqualTo(9_000);
        assertThat(guess(failures(9), 100).points()).isEqualTo(1_000);
        assertThat(failures(9).closed()).isFalse();
        assertThat(failures(10)).returns(0, RoundState::points).returns(true, RoundState::closed);
    }

    @Test
    void anotherSeasonIsNotTheAnswer() {
        var result = engine.submit(PAYLOAD, RoundState.initial(), Submission.anime(101));
        assertThat(result.correct()).isFalse();
        assertThat(result.state().closed()).isFalse();
    }

    @Test
    void comparesGenresAsSets() {
        assertThat(cell(101, "genres").match()).isEqualTo(Match.EXACT);
        assertThat(cell(102, "genres").match()).isEqualTo(Match.PARTIAL);
        assertThat(cell(103, "genres").match()).isEqualTo(Match.NONE);
    }

    @Test
    void pointsTowardsTheSecretValue() {
        assertThat(cell(101, "year")).returns(Match.NONE, Cell::match).returns(Direction.UP, Cell::direction);
        assertThat(cell(102, "year").direction()).isEqualTo(Direction.DOWN);
        assertThat(cell(101, "episodes").direction()).isEqualTo(Direction.DOWN);
        assertThat(cell(103, "year")).returns(Match.EXACT, Cell::match).returns(null, Cell::direction);
        assertThat(cell(102, "score")).returns(Match.NONE, Cell::match).returns(null, Cell::direction).returns(null, Cell::value);
        assertThat(cell(102, "studio").match()).isEqualTo(Match.NONE);
    }

    @Test
    void columnsKeepTheirOrder() {
        var view = (AnidleEngine.View) engine.view(PAYLOAD, failures(1));
        assertThat(view.guesses().get(0).cells()).extracting(Cell::key)
                .containsExactly("genres", "studio", "year", "season", "format", "source", "episodes", "score");
    }

    @Test
    void tagsAppearAfterFiveFailuresAndTheAnswerNeverDoes() {
        assertThat(((AnidleEngine.View) engine.view(PAYLOAD, failures(4))).tags()).isEmpty();
        assertThat(((AnidleEngine.View) engine.view(PAYLOAD, failures(5))).tags()).hasSize(3);
        assertThat(GameJson.write(engine.view(PAYLOAD, failures(9)))).doesNotContain("Secreto", "Hidden", ":100,", ":100}");
    }

    @Test
    void rejectsRepeatedUnknownAndClues() {
        RoundState state = failures(1);
        assertThatThrownBy(() -> guess(state, 1)).isInstanceOf(IllegalArgumentException.class).hasMessage("Ya probaste ese anime");
        assertThatThrownBy(() -> guess(state, 99999)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> engine.submit(PAYLOAD, state, Submission.askClue())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> engine.submit(PAYLOAD, state, new Submission(null, null, false))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void stateSurvivesJson() {
        RoundState state = failures(3);
        assertThat(GameJson.read(GameJson.write(state), RoundState.class)).isEqualTo(state);
    }
}

package com.graso.anitrack.game.engine;

import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.engine.CharactersEngine.Item;
import com.graso.anitrack.game.repository.CatalogAnimeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CharactersEngineTest {

    private final CatalogAnimeRepository repository = mock(CatalogAnimeRepository.class);
    private final CharactersEngine engine = new CharactersEngine(new CatalogService(repository));
    private final List<Item> items = IntStream.rangeClosed(1, 4)
            .mapToObj(i -> new Item("Persona" + "abcd".charAt(i - 1) + " Xavier" + i, List.of(), i, UUID.randomUUID())).toList();
    private final String payload = GameJson.write(new CharactersEngine.Payload(items));

    @BeforeEach
    void catalog() {
        when(repository.findAllByOrderByPopularityRankAsc()).thenReturn(List.of(
                GameFixtures.anime(1, 1).build(), GameFixtures.anime(2, 2).build(), GameFixtures.anime(3, 3).build(),
                GameFixtures.anime(4, 4).build(), GameFixtures.anime(5, 5).franchiseId(1).build()));
    }

    private RoundState submit(List<CharacterAnswer> answers) {
        return engine.submit(payload, RoundState.initial(), Submission.characters(answers)).state();
    }

    private List<CharacterAnswer> answers(boolean names, boolean animes) {
        return items.stream().map(i -> new CharacterAnswer(names ? i.name() : "", animes ? i.animeId() : null)).toList();
    }

    @Test
    void scoresNamesAndAnimesSeparatelyInASingleSubmission() {
        assertThat(submit(answers(true, true))).returns(2_500, RoundState::points).returns(true, RoundState::closed);
        assertThat(submit(answers(true, false)).points()).isEqualTo(1_600);
        assertThat(submit(answers(false, true)).points()).isEqualTo(900);
        assertThat(submit(answers(false, false))).returns(0, RoundState::points).returns(true, RoundState::closed);
        assertThat(engine.maxPoints()).isEqualTo(2_500);
    }

    @Test
    void acceptsAnotherSeasonOfTheSameFranchise() {
        assertThat(submit(List.of(new CharacterAnswer(null, 5), new CharacterAnswer(null, null),
                new CharacterAnswer(null, null), new CharacterAnswer(null, null))).points()).isEqualTo(225);
    }

    @Test
    void needsExactlyFourAnswers() {
        assertThatThrownBy(() -> submit(answers(true, true).subList(0, 3))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> engine.submit(payload, RoundState.initial(), Submission.askClue())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void viewOnlyHasPortraits() {
        String view = GameJson.write(engine.view(payload, RoundState.initial()));
        assertThat(view).contains(items.get(0).media().toString()).doesNotContain("Xavier", "animeId", "English");
    }

    @Test
    void solutionTellsWhatWasRight() {
        var solution = (CharactersEngine.Solution) engine.solution(payload, submit(answers(true, false)));
        assertThat(solution.characters().get(0))
                .returns(true, CharactersEngine.Reveal::nameCorrect).returns(false, CharactersEngine.Reveal::animeCorrect)
                .returns(400, CharactersEngine.Reveal::points);
        // ronda anulada: no hay respuestas que comparar
        assertThat(((CharactersEngine.Solution) engine.solution(payload, RoundState.initial().close(2500))).characters()).hasSize(4);
    }
}

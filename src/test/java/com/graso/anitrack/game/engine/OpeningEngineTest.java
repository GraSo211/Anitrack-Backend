package com.graso.anitrack.game.engine;

import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.repository.CatalogAnimeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OpeningEngineTest {

    private final CatalogAnimeRepository repository = mock(CatalogAnimeRepository.class);
    private final OpeningEngine engine = new OpeningEngine(new CatalogService(repository));
    private final UUID audio = UUID.randomUUID();
    private final UUID blurred = UUID.randomUUID();
    private final UUID video = UUID.randomUUID();
    private final String payload = GameJson.write(new OpeningEngine.Payload(1, "Guren no Yumiya", "Linked Horizon", List.of(audio), blurred, video));

    @BeforeEach
    void setUp() {
        when(repository.findAllByOrderByPopularityRankAsc()).thenReturn(List.of(
                GameFixtures.anime(1, 1).romaji("Shingeki no Kyojin").year(2013).build(), GameFixtures.anime(2, 2).build()));
    }

    private OpeningEngine.View view(String payload, RoundState state) {
        OpeningEngine.View view = (OpeningEngine.View) engine.view(payload, state);
        assertThat(GameJson.write(view)).doesNotContain("Guren", "Shingeki", "animeId");
        return view;
    }

    @Test
    void goesFromTheSongToTheBlurredVideoAndThenTheClearOne() {
        RoundState state = RoundState.initial();
        OpeningEngine.View song = view(payload, state);
        assertThat(song).returns(audio, OpeningEngine.View::clip).returns(2000, OpeningEngine.View::pointsAvailable)
                .returns(null, OpeningEngine.View::video).returns(null, OpeningEngine.View::year);
        assertThat(GameJson.write(song)).doesNotContain(blurred.toString(), video.toString());

        state = engine.submit(payload, state, Submission.askClue()).state();
        OpeningEngine.View hazy = view(payload, state);
        assertThat(hazy).returns(blurred, OpeningEngine.View::video).returns(true, OpeningEngine.View::blurred)
                .returns(1000, OpeningEngine.View::pointsAvailable).returns(2013, OpeningEngine.View::year)
                .returns(null, OpeningEngine.View::artist).returns(null, OpeningEngine.View::titleMask);
        assertThat(GameJson.write(hazy)).doesNotContain(video.toString());

        state = engine.submit(payload, state, Submission.anime(2)).state();
        assertThat(view(payload, state)).returns(video, OpeningEngine.View::video).returns(false, OpeningEngine.View::blurred)
                .returns(500, OpeningEngine.View::pointsAvailable).returns("Linked Horizon", OpeningEngine.View::artist)
                .returns("S_______ n_ K_____", OpeningEngine.View::titleMask);

        RoundState last = state;
        assertThatThrownBy(() -> engine.submit(payload, last, Submission.askClue())).isInstanceOf(IllegalArgumentException.class);
        assertThat(engine.submit(payload, last, Submission.anime(1)).state()).returns(true, RoundState::closed).returns(500, RoundState::points);
        assertThat(engine.submit(payload, RoundState.initial(), Submission.anime(1)).state().points()).isEqualTo(2000);
        assertThat((OpeningEngine.Solution) engine.solution(payload, last))
                .returns("Guren no Yumiya", OpeningEngine.Solution::song).returns(audio, OpeningEngine.Solution::clip)
                .returns(video, OpeningEngine.Solution::video);
    }

    /** Los retos y partidas guardados antes de que hubiera video, con cuatro recortes y cuatro niveles. */
    @Test
    void oldRoundsAreStillPlayableWithTheirLongestClip() {
        String old = "{\"animeId\":1,\"song\":\"Guren no Yumiya\",\"artist\":null,\"clips\":[\"%s\",\"%s\"]}".formatted(blurred, audio);
        RoundState fourthLevel = new RoundState(3, 0, false, List.of(), List.of());
        assertThat(view(old, fourthLevel)).returns(audio, OpeningEngine.View::clip).returns(null, OpeningEngine.View::video)
                .returns(2, OpeningEngine.View::level).returns(500, OpeningEngine.View::pointsAvailable);
        assertThat(engine.submit(old, fourthLevel, Submission.anime(2)).state()).returns(true, RoundState::closed);
        assertThatThrownBy(() -> engine.submit(old, fourthLevel, Submission.askClue())).isInstanceOf(IllegalArgumentException.class);
    }
}

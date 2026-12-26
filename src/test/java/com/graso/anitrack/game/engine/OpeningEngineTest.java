package com.graso.anitrack.game.engine;

import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.repository.CatalogAnimeRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OpeningEngineTest {

    private final CatalogAnimeRepository repository = mock(CatalogAnimeRepository.class);
    private final OpeningEngine engine = new OpeningEngine(new CatalogService(repository));
    private final List<UUID> clips = Stream.generate(UUID::randomUUID).limit(4).toList();
    private final String payload = GameJson.write(new OpeningEngine.Payload(1, "Guren no Yumiya", "Linked Horizon", clips));

    @Test
    void revealsLongerClipsAndThenTextClues() {
        when(repository.findAllByOrderByPopularityRankAsc()).thenReturn(List.of(GameFixtures.anime(1, 1).romaji("Shingeki no Kyojin").year(2013).build()));
        RoundState state = RoundState.initial();
        int[] seconds = {3, 8, 15, 30};
        for (int level = 0; level < 4; level++) {
            OpeningEngine.View view = (OpeningEngine.View) engine.view(payload, state);
            assertThat(view).returns(seconds[level], OpeningEngine.View::seconds).returns(clips.get(level), OpeningEngine.View::clip)
                    .returns(level >= 2 ? 2013 : null, OpeningEngine.View::year)
                    .returns(level == 3 ? "Linked Horizon" : null, OpeningEngine.View::artist)
                    .returns(level == 3 ? "S_______ n_ K_____" : null, OpeningEngine.View::titleMask);
            assertThat(GameJson.write(view)).doesNotContain("Guren", "Shingeki", "animeId");
            for (int later = level + 1; later < 4; later++) {
                assertThat(GameJson.write(view)).doesNotContain(clips.get(later).toString());
            }
            if (level < 3) {
                state = engine.submit(payload, state, Submission.askClue()).state();
            }
        }
        assertThat(engine.submit(payload, RoundState.initial(), Submission.anime(1)).state().points()).isEqualTo(2000);
        assertThat((OpeningEngine.Solution) engine.solution(payload, state))
                .returns("Guren no Yumiya", OpeningEngine.Solution::song).returns(clips.get(3), OpeningEngine.Solution::clip);
    }
}

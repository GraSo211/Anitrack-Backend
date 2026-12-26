package com.graso.anitrack.game.engine;

import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.catalog.CatalogOption;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.model.GameType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static com.graso.anitrack.game.model.GameRules.*;

/** Cuatro retratos por ronda y un solo envío: suma por cada nombre y por cada anime. */
@Component
@RequiredArgsConstructor
public class CharactersEngine implements GameEngine {

    public record Item(String name, List<String> alternatives, int animeId, UUID media) {
    }

    public record Payload(List<Item> items) {
    }

    public record View(List<UUID> portraits) {
    }

    public record Reveal(String name, CatalogOption anime, boolean nameCorrect, boolean animeCorrect, int points) {
    }

    public record Solution(List<Reveal> characters) {
    }

    private final CatalogService catalog;

    @Override
    public GameType type() {
        return GameType.CHARACTERS;
    }

    @Override
    public int maxPoints() {
        return PORTRAITS * (NAME_POINTS + ANIME_POINTS);
    }

    @Override
    public StepResult submit(String payload, RoundState state, Submission submission) {
        List<CharacterAnswer> answers = submission.characters();
        List<Item> items = items(payload);
        if (submission.clue() || answers == null || answers.size() != items.size()) {
            throw new IllegalArgumentException("Hay que responder los cuatro personajes juntos");
        }
        int points = IntStream.range(0, items.size()).map(i -> reveal(items.get(i), answers.get(i)).points()).sum();
        return new StepResult(state.withAnswers(answers).close(points), points == maxPoints());
    }

    @Override
    public Object view(String payload, RoundState state) {
        return new View(items(payload).stream().map(Item::media).toList());
    }

    @Override
    public Object solution(String payload, RoundState state) {
        List<Item> items = items(payload);
        CharacterAnswer nothing = new CharacterAnswer(null, null);
        return new Solution(IntStream.range(0, items.size())
                .mapToObj(i -> reveal(items.get(i), i < state.answers().size() ? state.answers().get(i) : nothing)).toList());
    }

    private Reveal reveal(Item item, CharacterAnswer answer) {
        boolean name = NameMatcher.matches(answer.name(), item.name(), item.alternatives());
        boolean anime = answer.animeId() != null && catalog.sameFranchise(answer.animeId(), item.animeId());
        return new Reveal(item.name(), CatalogOption.from(catalog.require(item.animeId())), name, anime,
                (name ? NAME_POINTS : 0) + (anime ? ANIME_POINTS : 0));
    }

    private static List<Item> items(String payload) {
        return GameJson.read(payload, Payload.class).items();
    }
}

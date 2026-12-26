package com.graso.anitrack.game.engine;

import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.catalog.CatalogOption;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.model.CatalogAnime;
import com.graso.anitrack.game.model.GameType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.graso.anitrack.game.model.GameRules.*;

/** Un anime secreto: cada intento muestra en qué se parece. */
@Component
@RequiredArgsConstructor
public class AnidleEngine implements GameEngine {

    public enum Match {EXACT, PARTIAL, NONE}

    /** Hacia dónde está el valor buscado respecto del intentado. */
    public enum Direction {UP, DOWN}

    public record Payload(int animeId) {
    }

    public record Cell(String key, Object value, Match match, Direction direction) {
    }

    public record Guess(CatalogOption anime, List<Cell> cells) {
    }

    public record View(int attemptsLeft, int pointsAvailable, List<Guess> guesses, List<String> tags) {
    }

    public record Solution(CatalogOption anime) {
    }

    private final CatalogService catalog;

    @Override
    public GameType type() {
        return GameType.ANIDLE;
    }

    @Override
    public int maxPoints() {
        return MAX_SCORE;
    }

    @Override
    public StepResult submit(String payload, RoundState state, Submission submission) {
        if (submission.clue() || submission.animeId() == null) {
            throw new IllegalArgumentException("Elegí un anime de la lista");
        }
        int guess = catalog.require(submission.animeId()).getAnilistId();
        if (state.guesses().contains(guess)) {
            throw new IllegalArgumentException("Ya probaste ese anime");
        }
        int failures = state.guesses().size();
        RoundState next = state.withGuess(guess);
        if (guess == secretId(payload)) {
            return new StepResult(next.close(MAX_SCORE - failures * ANIDLE_PENALTY), true);
        }
        boolean lastAttempt = next.guesses().size() == ANIDLE_ATTEMPTS;
        return new StepResult(lastAttempt ? next.close(0) : next, false);
    }

    @Override
    public Object view(String payload, RoundState state) {
        CatalogAnime secret = catalog.require(secretId(payload));
        int used = state.guesses().size();
        return new View(ANIDLE_ATTEMPTS - used, MAX_SCORE - used * ANIDLE_PENALTY,
                state.guesses().stream().map(id -> compare(catalog.require(id), secret)).toList(),
                used >= ANIDLE_TAGS_AFTER ? secret.getTags().stream().limit(ANIDLE_TAGS).toList() : List.of());
    }

    @Override
    public Object solution(String payload, RoundState state) {
        return new Solution(CatalogOption.from(catalog.require(secretId(payload))));
    }

    private static int secretId(String payload) {
        return GameJson.read(payload, Payload.class).animeId();
    }

    private static Guess compare(CatalogAnime guess, CatalogAnime secret) {
        return new Guess(CatalogOption.from(guess), List.of(
                genres(guess.getGenres(), secret.getGenres()),
                same("studio", guess.getStudio(), secret.getStudio()),
                number("year", guess.getYear(), secret.getYear()),
                same("season", guess.getSeason(), secret.getSeason()),
                same("format", guess.getFormat(), secret.getFormat()),
                same("source", guess.getSource(), secret.getSource()),
                number("episodes", guess.getEpisodes(), secret.getEpisodes()),
                number("score", guess.getScore(), secret.getScore())));
    }

    private static Cell genres(List<String> guess, List<String> secret) {
        Set<String> common = new HashSet<>(guess);
        common.retainAll(secret);
        Match match = new HashSet<>(guess).equals(new HashSet<>(secret)) ? Match.EXACT
                : common.isEmpty() ? Match.NONE : Match.PARTIAL;
        return new Cell("genres", guess, match, null);
    }

    private static Cell same(String key, String guess, String secret) {
        return new Cell(key, guess, guess != null && guess.equals(secret) ? Match.EXACT : Match.NONE, null);
    }

    private static Cell number(String key, Integer guess, Integer secret) {
        if (guess == null || secret == null) {
            return new Cell(key, guess, Match.NONE, null);
        }
        if (guess.equals(secret)) {
            return new Cell(key, guess, Match.EXACT, null);
        }
        return new Cell(key, guess, Match.NONE, secret > guess ? Direction.UP : Direction.DOWN);
    }
}

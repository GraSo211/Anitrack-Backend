package com.graso.anitrack.game.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Avance de un jugador en una ronda.
 *
 * @param level   nivel de pista, desde 0
 * @param points  puntos ganados; definitivos con la ronda cerrada
 * @param guesses ids de AniList ya intentados, en orden
 * @param answers respuestas de Personajes
 */
public record RoundState(int level, int points, boolean closed, List<Integer> guesses, List<CharacterAnswer> answers) {

    public static RoundState initial() {
        return new RoundState(0, 0, false, List.of(), List.of());
    }

    public RoundState withGuess(int animeId) {
        List<Integer> next = new ArrayList<>(guesses);
        next.add(animeId);
        return new RoundState(level, points, closed, List.copyOf(next), answers);
    }

    public RoundState nextLevel() {
        return new RoundState(level + 1, points, closed, guesses, answers);
    }

    public RoundState close(int earned) {
        return new RoundState(level, earned, true, guesses, answers);
    }

    public RoundState withAnswers(List<CharacterAnswer> given) {
        return new RoundState(level, points, closed, guesses, List.copyOf(given));
    }
}

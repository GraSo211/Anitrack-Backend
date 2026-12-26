package com.graso.anitrack.game.engine;

import java.util.List;

/** Lo que envía el jugador: un anime, los personajes de una ronda o un pedido de pista. */
public record Submission(Integer animeId, List<CharacterAnswer> characters, boolean clue) {

    public static Submission anime(int id) {
        return new Submission(id, null, false);
    }

    public static Submission askClue() {
        return new Submission(null, null, true);
    }

    public static Submission characters(List<CharacterAnswer> answers) {
        return new Submission(null, answers, false);
    }
}

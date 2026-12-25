package com.graso.anitrack.game.engine;

import com.graso.anitrack.game.model.GameType;

/** Reglas de un juego. No guarda nada: recibe el reto y el avance, y devuelve el avance nuevo. */
public interface GameEngine {

    GameType type();

    /** @throws IllegalArgumentException si la respuesta no es válida; no gasta intento */
    StepResult submit(String payload, RoundState state, Submission submission);

    /** Lo que el jugador puede ver con la ronda abierta. Nunca la respuesta. */
    Object view(String payload, RoundState state);

    /** La respuesta; solo se muestra con la ronda cerrada. */
    Object solution(String payload, RoundState state);

    /** Puntos máximos de una ronda, los que da si se anula. */
    int maxPoints();
}

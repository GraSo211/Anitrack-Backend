package com.graso.anitrack.game.controller.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Estado de una partida para mostrar.
 *
 * @param round      lo visible de la ronda abierta; {@code null} al terminar
 * @param lastResult qué pasó con la última respuesta; {@code null} al abrir o retomar
 * @param summary    rondas cerradas, con sus respuestas
 */
public record PlayResponse(
        UUID playId,
        String game,
        LocalDate day,
        int score,
        int totalRounds,
        int currentRound,
        boolean finished,
        String difficulty,
        Object round,
        LastResult lastResult,
        List<RoundSummary> summary
) {
    public record LastResult(boolean correct, boolean roundClosed, int points) {
    }

    public record RoundSummary(int position, int points, boolean voided, Object view, Object solution) {
    }
}

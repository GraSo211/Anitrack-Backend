package com.graso.anitrack.game.controller.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record TodayResponse(LocalDate day, Instant nextReset, int streak, List<GameToday> games) {

    public enum Status {NEW, IN_PROGRESS, FINISHED}

    /** @param position puesto en el ranking de hoy; {@code null} si no participa */
    public record GameToday(String game, boolean available, Status status, Integer score, Integer position) {
    }
}

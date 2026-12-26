package com.graso.anitrack.game.controller.dto;

import com.graso.anitrack.game.catalog.CatalogOption;
import com.graso.anitrack.game.material.MaterialProvider.Preview;
import com.graso.anitrack.game.model.Difficulty;
import com.graso.anitrack.game.model.MaterialStatus;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Datos del panel de juegos. */
public final class AdminGameDtos {

    private AdminGameDtos() {
    }

    public record MaterialResponse(UUID id, MaterialStatus status, Difficulty difficulty, LocalDate lastUsedOn,
                                   CatalogOption anime, Preview preview) {
    }

    public record MaterialPageResponse(int total, List<MaterialResponse> items) {
    }

    public record StatusRequest(@NotNull MaterialStatus status) {
    }

    public record StockResponse(String game, int daysLeft) {
    }

    public record RoundResponse(UUID id, int position, Difficulty difficulty, boolean automatic, boolean voided,
                                boolean replaceable, Object view, Object solution) {
    }

    public record ChallengeResponse(String game, List<RoundResponse> rounds) {
    }
}

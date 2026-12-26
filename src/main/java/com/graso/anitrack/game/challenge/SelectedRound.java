package com.graso.anitrack.game.challenge;

import com.graso.anitrack.game.model.Difficulty;
import com.graso.anitrack.game.model.GameMaterial;

import java.util.List;
import java.util.UUID;

/** @param automatic si usa material que ningún admin aprobó */
public record SelectedRound(Difficulty difficulty, boolean automatic, String payload, List<GameMaterial> materials) {

    public List<UUID> materialIds() {
        return materials.stream().map(GameMaterial::getId).toList();
    }
}

package com.graso.anitrack.game.challenge;

import com.graso.anitrack.game.model.Difficulty;
import com.graso.anitrack.game.model.GameMaterial;

import java.util.List;

/** @param automatic si usa material que ningún admin aprobó */
public record SelectedRound(Difficulty difficulty, boolean automatic, String payload, List<GameMaterial> materials) {
}

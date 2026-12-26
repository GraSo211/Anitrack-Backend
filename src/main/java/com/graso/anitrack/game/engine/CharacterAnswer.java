package com.graso.anitrack.game.engine;

import jakarta.validation.constraints.Size;

public record CharacterAnswer(@Size(max = 80) String name, Integer animeId) {
}

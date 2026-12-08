package com.graso.anitrack.administrator.controller.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record HiddenAiringAnimeRequest(
        @NotNull(message = "El id de AniList es obligatorio")
        @Positive(message = "El id de AniList debe ser positivo") Integer anilistId,
        String title
) {

}

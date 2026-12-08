package com.graso.anitrack.administrator.controller.dto;

import java.time.LocalDateTime;

public record HiddenAiringAnimeResponse(
        int anilistId,
        String title,
        LocalDateTime createdAt
) {

}

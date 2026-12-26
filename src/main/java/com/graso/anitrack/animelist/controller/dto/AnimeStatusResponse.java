package com.graso.anitrack.animelist.controller.dto;

import com.graso.anitrack.animelist.model.AnimeStatus;

public record AnimeStatusResponse(
        String status,
        int score,
        int numEpisodes,
        boolean rewatching,
        int timesRewatched,
        String comments,
        String startDate,
        String finishDate
) {
    public static AnimeStatusResponse from(AnimeStatus animeStatus) {
        return new AnimeStatusResponse(
                animeStatus.status(),
                animeStatus.score(),
                animeStatus.numEpisodes(),
                animeStatus.rewatching(),
                animeStatus.timesRewatched(),
                animeStatus.comments(),
                animeStatus.startDate(),
                animeStatus.finishDate()
        );
    }
}

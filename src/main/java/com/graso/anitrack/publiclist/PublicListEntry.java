package com.graso.anitrack.publiclist;

import java.util.List;

/** Un anime de una lista pública de MyAnimeList; {@code duration} es por episodio, en segundos. */
public record PublicListEntry(
        int id,
        String title,
        String cover,
        List<String> genres,
        int episodes,
        int duration,
        boolean adult,
        String status,
        int score,
        int episodesWatched,
        String updatedAt
) {
}

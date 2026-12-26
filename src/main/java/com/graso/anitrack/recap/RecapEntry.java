package com.graso.anitrack.recap;

import java.util.List;

/** Un anime de la lista de quien pide su recap. {@code duration} es por episodio, en segundos; 0 es "sin dato". */
public record RecapEntry(
        int id,
        String title,
        String cover,
        List<String> genres,
        List<String> studios,
        int episodes,
        int duration,
        boolean adult,
        String status,
        int score,
        double meanScore,
        int premiereYear,
        int episodesWatched,
        String finishDate,
        String updatedAt
) {
    boolean counts() {
        return "completed".equals(status) && !adult;
    }

    int seenEpisodes() {
        return episodesWatched > 0 ? episodesWatched : episodes;
    }

    long seenSeconds() {
        return (long) seenEpisodes() * duration;
    }
}

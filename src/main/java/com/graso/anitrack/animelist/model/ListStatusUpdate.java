package com.graso.anitrack.animelist.model;

/** Cambios sobre un anime de la lista; un campo null no se toca. */
public record ListStatusUpdate(
        String status,
        Integer score,
        Integer numEpisodes,
        Boolean rewatching,
        Integer timesRewatched,
        String comments
) {
}

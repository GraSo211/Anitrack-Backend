package com.graso.anitrack.anime.model;

import java.util.List;

/** Ficha de AniList para el catálogo de juegos. {@code relatedIds}: precuelas y secuelas directas. */
public record CatalogEntry(
        int id,
        Integer malId,
        String romaji,
        String english,
        List<String> synonyms,
        List<String> genres,
        List<String> tags,
        Integer year,
        Integer episodes,
        Integer score,
        String season,
        String format,
        String source,
        String studio,
        boolean sequel,
        List<Integer> relatedIds
) {
}

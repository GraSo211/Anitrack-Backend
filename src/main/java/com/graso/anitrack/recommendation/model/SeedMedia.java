package com.graso.anitrack.recommendation.model;

import java.util.List;

/** Lo que AniList sabe de una semilla: sus géneros y las recomendaciones ya filtradas. */
public record SeedMedia(Integer idMal, List<String> genres, List<RecommendedAnime> recommendations) {
}

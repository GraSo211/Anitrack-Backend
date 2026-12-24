package com.graso.anitrack.recommendation.model;

import com.graso.anitrack.anime.model.AnimeCard;

import java.util.List;

/**
 * @param prequelMalIds MAL ids de las precuelas relevantes (vacía si no hay); admite null
 *                      para una precuela sin MAL id
 */
public record RecommendedAnime(int rating, AnimeCard anime, List<Integer> prequelMalIds) {
}

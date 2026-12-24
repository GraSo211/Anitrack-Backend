package com.graso.anitrack.recommendation.model;

import com.graso.anitrack.anime.model.AnimeCard;

import java.util.List;

public record Recommendation(AnimeCard anime, List<String> becauseOf) {
}

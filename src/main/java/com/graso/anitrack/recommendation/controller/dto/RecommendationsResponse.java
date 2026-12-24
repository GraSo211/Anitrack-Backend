package com.graso.anitrack.recommendation.controller.dto;

import com.graso.anitrack.anime.controller.dto.AnimeCardResponse;
import com.graso.anitrack.recommendation.model.Recommendations;

import java.util.List;

public record RecommendationsResponse(int basedOn, List<Item> recommendations) {

    public record Item(AnimeCardResponse anime, List<String> becauseOf) {
    }

    public static RecommendationsResponse from(Recommendations recommendations) {
        return new RecommendationsResponse(
                recommendations.basedOn(),
                recommendations.recommendations().stream()
                        .map(r -> new Item(AnimeCardResponse.from(r.anime()), r.becauseOf()))
                        .toList()
        );
    }
}

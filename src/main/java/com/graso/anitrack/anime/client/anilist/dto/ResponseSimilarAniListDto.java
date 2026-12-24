package com.graso.anitrack.anime.client.anilist.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ResponseSimilarAniListDto(Data data) {
    public record Data(
            @JsonProperty("Media") Media media
    ) {
        public record Media(ResponseRecommendationsAniListDto.Data.Recommendations recommendations) {
        }
    }
}

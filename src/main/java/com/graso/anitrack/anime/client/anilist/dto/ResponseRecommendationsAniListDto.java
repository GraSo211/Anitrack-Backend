package com.graso.anitrack.anime.client.anilist.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.graso.anitrack.anime.model.MediaCoverImage;
import com.graso.anitrack.anime.model.MediaTitle;
import com.graso.anitrack.recommendation.model.PartialDate;

import java.util.List;

public record ResponseRecommendationsAniListDto(Data data) {
    public record Data(
            @JsonProperty("Page") Page page
    ) {
        public record Page(List<Media> media) {
        }

        public record Media(Integer idMal, List<String> genres, Recommendations recommendations) {
        }

        public record Recommendations(List<Node> nodes) {
        }

        public record Node(Integer rating, Recommended mediaRecommendation) {
        }

        public record Recommended(
                int id,
                Integer idMal,
                String type,
                Boolean isAdult,
                MediaTitle title,
                MediaCoverImage coverImage,
                String format,
                Integer averageScore,
                List<String> genres,
                PartialDate startDate,
                Relations relations
        ) {
        }

        public record Relations(List<Edge> edges) {
        }

        public record Edge(String relationType, Related node) {
        }

        public record Related(Integer idMal, String type, String format, PartialDate startDate) {
        }
    }
}

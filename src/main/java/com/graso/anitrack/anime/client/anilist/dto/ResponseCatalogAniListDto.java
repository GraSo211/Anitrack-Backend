package com.graso.anitrack.anime.client.anilist.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.graso.anitrack.anime.model.MediaTitle;

import java.util.List;

public record ResponseCatalogAniListDto(Data data) {
    public record Data(@JsonProperty("Page") Page page) {
    }

    public record Page(List<Media> media) {
    }

    public record Media(
            int id,
            Integer idMal,
            MediaTitle title,
            List<String> synonyms,
            List<String> genres,
            List<Tag> tags,
            Integer seasonYear,
            StartDate startDate,
            String season,
            Integer episodes,
            Integer averageScore,
            String format,
            String source,
            Studios studios,
            Relations relations
    ) {
    }

    public record StartDate(Integer year) {
    }

    public record Tag(String name, Integer rank, boolean isMediaSpoiler, boolean isGeneralSpoiler) {
    }

    public record Studios(List<Studio> nodes) {
    }

    public record Studio(String name) {
    }

    public record Relations(List<Edge> edges) {
    }

    public record Edge(String relationType, Node node) {
    }

    public record Node(int id, String type) {
    }
}

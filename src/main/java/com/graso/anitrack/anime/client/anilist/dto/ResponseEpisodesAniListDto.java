package com.graso.anitrack.anime.client.anilist.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record ResponseEpisodesAniListDto(Data data) {
    public record Data(@JsonProperty("Media") Media media) {
    }

    public record Media(List<Episode> streamingEpisodes) {
    }

    public record Episode(String title, String thumbnail) {
    }
}

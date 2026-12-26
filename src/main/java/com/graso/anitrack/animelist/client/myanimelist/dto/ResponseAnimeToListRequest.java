package com.graso.anitrack.animelist.client.myanimelist.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.OffsetDateTime;
import java.util.List;

public record ResponseAnimeToListRequest(
        String status,
        Integer score,
        @JsonProperty("num_episodes_watched")
        Integer numEpisodesWatched,
        @JsonProperty("is_rewatching")
        Boolean isRewatching,
        OffsetDateTime updatedAt,
        Integer priority,
        @JsonProperty("num_times_rewatched")
        Integer numTimesRewatched,
        Integer rewatchValue,
        List<String> tags,
        String comments,
        @JsonProperty("start_date")
        String startDate,
        @JsonProperty("finish_date")
        String finishDate
) {
}

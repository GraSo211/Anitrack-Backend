package com.graso.anitrack.anime.client.anilist.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.graso.anitrack.anime.model.MediaCoverImage;
import com.graso.anitrack.anime.model.MediaTitle;

import java.util.List;

public record ResponseReleasingAnimesAniListDto(Data data) {
    public record Data(@JsonProperty("Page") Page page) {
        public record Page(
                PageInfo pageInfo,
                List<Schedule> airingSchedules
        ) {
            public record PageInfo(
                    int currentPage,
                    boolean hasNextPage
            ) {
            }

            public record Schedule(
                    int id,
                    int airingAt,
                    int timeUntilAiring,
                    int episode,
                    int mediaId,
                    Media media
            ) {
            }

            public record Media(
                    int id,
                    Integer idMal,
                    boolean isAdult,
                    List<Tag> tags,
                    MediaTitle title,
                    MediaCoverImage coverImage
            ) {
            }

            public record Tag(String name, Integer rank) {
            }
        }
    }
}

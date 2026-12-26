package com.graso.anitrack.anime.client.anilist.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record ResponseBatchAniListDto(Data data) {

    public record Data(@JsonProperty("Page") Page page) {
    }

    public record Page(List<ResponseFetchByIdAniListDto.Data.Media> media) {
    }
}

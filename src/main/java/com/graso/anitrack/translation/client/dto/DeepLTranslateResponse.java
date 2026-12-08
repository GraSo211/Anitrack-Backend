package com.graso.anitrack.translation.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record DeepLTranslateResponse(List<Translation> translations) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Translation(String text) {
    }
}

package com.graso.anitrack.translation.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** Un elemento de la respuesta de /translate de Azure: {"translations":[{"text":"...","to":"es"}]}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AzureTranslateResponse(List<Translation> translations) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Translation(String text) {
    }
}

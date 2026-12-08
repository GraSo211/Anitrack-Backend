package com.graso.anitrack.translation.client.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record DeepLTranslateRequest(
        List<String> text,
        @JsonProperty("source_lang") String sourceLang,
        @JsonProperty("target_lang") String targetLang,
        @JsonProperty("tag_handling") String tagHandling
) {
}

package com.graso.anitrack.translation.client.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Un elemento del array que recibe /translate de Azure: [{"Text": "..."}]. */
public record AzureTranslateRequest(@JsonProperty("Text") String text) {
}

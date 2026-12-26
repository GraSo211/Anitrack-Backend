package com.graso.anitrack.anime.client.anilist.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record ResponseGameCharacterAniListDto(Data data) {
    public record Data(@JsonProperty("Media") Media media) {
    }

    public record Media(Characters characters) {
    }

    public record Characters(List<Node> nodes) {
    }

    public record Node(Name name, Image image) {
    }

    public record Name(String full, @JsonProperty("native") String nativeName, List<String> alternative) {
    }

    public record Image(String large) {
    }
}

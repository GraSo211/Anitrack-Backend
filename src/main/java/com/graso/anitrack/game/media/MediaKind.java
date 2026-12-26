package com.graso.anitrack.game.media;

import java.util.Set;

public enum MediaKind {
    IMAGE(Set.of("image/jpeg", "image/png", "image/webp")),
    AUDIO(Set.of("audio/ogg", "application/ogg"));

    private final Set<String> contentTypes;

    MediaKind(Set<String> contentTypes) {
        this.contentTypes = contentTypes;
    }

    boolean accepts(String contentType) {
        return contentTypes.contains(contentType);
    }
}

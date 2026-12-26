package com.graso.anitrack.game.media;

import java.util.Set;

public enum MediaKind {
    IMAGE(Set.of("image/jpeg", "image/png", "image/webp")),
    AUDIO(Set.of("audio/mp4", "audio/x-m4a", "audio/m4a", "audio/x-m4p", "audio/aac", "audio/mpeg", "video/mp4"));

    private final Set<String> contentTypes;

    MediaKind(Set<String> contentTypes) {
        this.contentTypes = contentTypes;
    }

    boolean accepts(String contentType) {
        return contentTypes.contains(contentType);
    }
}

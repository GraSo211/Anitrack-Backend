package com.graso.anitrack.game.media;

import java.util.Set;

public enum MediaKind {
    IMAGE(Set.of("image/jpeg", "image/png", "image/webp")),
    AUDIO(Set.of("audio/ogg", "application/ogg")),
    VIDEO(Set.of("video/webm", "video/mp4")),
    /** El mismo video que {@link #VIDEO}, sin detalle suficiente para reconocer textos. */
    BLURRED_VIDEO(VIDEO.contentTypes);

    private final Set<String> contentTypes;

    MediaKind(Set<String> contentTypes) {
        this.contentTypes = contentTypes;
    }

    boolean isVideo() {
        return this == VIDEO || this == BLURRED_VIDEO;
    }

    boolean accepts(String contentType) {
        return contentTypes.contains(contentType);
    }
}

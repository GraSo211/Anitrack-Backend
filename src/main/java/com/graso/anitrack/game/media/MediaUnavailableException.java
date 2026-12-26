package com.graso.anitrack.game.media;

public class MediaUnavailableException extends RuntimeException {
    public MediaUnavailableException(String reason) {
        super(reason);
    }
}

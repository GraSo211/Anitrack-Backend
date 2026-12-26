package com.graso.anitrack.game.media;

/** El archivo está bien, pero este servidor no pudo prepararlo ahora. */
public class MediaProcessingException extends MediaUnavailableException {

    public MediaProcessingException(String message) {
        super(message);
    }
}

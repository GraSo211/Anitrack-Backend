package com.graso.anitrack.game.media;

public class MediaNotFoundException extends RuntimeException {
    public MediaNotFoundException() {
        super("Archivo desconocido");
    }
}

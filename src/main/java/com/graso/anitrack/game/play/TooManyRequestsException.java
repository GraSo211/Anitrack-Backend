package com.graso.anitrack.game.play;

public class TooManyRequestsException extends RuntimeException {
    public TooManyRequestsException() {
        super("Demasiados intentos seguidos. Esperá un momento.");
    }
}

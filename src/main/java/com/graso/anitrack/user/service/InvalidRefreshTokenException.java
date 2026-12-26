package com.graso.anitrack.user.service;

/** MyAnimeList ya no acepta el refresh token: hay que volver a iniciar sesión. */
public class InvalidRefreshTokenException extends RuntimeException {
    public InvalidRefreshTokenException() {
        super("La sesión venció");
    }
}

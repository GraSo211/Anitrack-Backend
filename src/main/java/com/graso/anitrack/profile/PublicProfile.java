package com.graso.anitrack.profile;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Locale;

/** Quien eligió compartir su perfil. Sin fila, el perfil no existe para los demás. */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "public_profile")
public class PublicProfile {

    @Id
    private Integer malUserId;
    @Column(nullable = false)
    private String username;
    /** El nombre en minúsculas: en MyAnimeList no se distinguen. */
    @Column(nullable = false, unique = true)
    private String usernameKey;
    @Column(length = 500)
    private String picture;
    @Column(nullable = false)
    private boolean showGames;
    @Column(nullable = false)
    private Instant createdAt;

    public PublicProfile(int malUserId, Instant createdAt) {
        this.malUserId = malUserId;
        this.createdAt = createdAt;
    }

    public void update(String newUsername, String newPicture, boolean newShowGames) {
        username = newUsername;
        usernameKey = key(newUsername);
        picture = newPicture;
        showGames = newShowGames;
    }

    public static String key(String username) {
        return username.toLowerCase(Locale.ROOT);
    }
}

package com.graso.anitrack.profile;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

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
    /** Ids de MyAnimeList separados por comas, en orden; null si no eligió ninguno. */
    private String favorites;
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

    public void chooseFavorites(List<Integer> ids) {
        favorites = ids.isEmpty() ? null : ids.stream().distinct().map(String::valueOf).collect(Collectors.joining(","));
    }

    public List<Integer> getFavorites() {
        return favorites == null ? List.of() : Arrays.stream(favorites.split(",")).map(Integer::valueOf).toList();
    }

    public static String key(String username) {
        return username.toLowerCase(Locale.ROOT);
    }
}

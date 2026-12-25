package com.graso.anitrack.game.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Objects;
import java.util.UUID;

/** Jugador: una cuenta de MyAnimeList (por su id numérico) o un invitado. */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "game_player")
public class GamePlayer {

    @Id
    private UUID id;
    @Column(unique = true)
    private Integer malUserId;
    @Column(unique = true)
    private UUID guestId;
    private String username;
    @Column(length = 500)
    private String picture;

    public static GamePlayer account(int malUserId, String username, String picture) {
        GamePlayer player = new GamePlayer();
        player.id = UUID.randomUUID();
        player.malUserId = malUserId;
        player.username = username;
        player.picture = picture;
        return player;
    }

    public static GamePlayer guest(UUID guestId) {
        GamePlayer player = new GamePlayer();
        player.id = UUID.randomUUID();
        player.guestId = guestId;
        return player;
    }

    public boolean isAccount() {
        return malUserId != null;
    }

    /** @return si algo cambió */
    public boolean updateProfile(String newUsername, String newPicture) {
        boolean changed = !Objects.equals(username, newUsername) || !Objects.equals(picture, newPicture);
        username = newUsername;
        picture = newPicture;
        return changed;
    }
}

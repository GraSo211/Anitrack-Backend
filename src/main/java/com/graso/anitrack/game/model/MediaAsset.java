package com.graso.anitrack.game.model;

import com.graso.anitrack.game.media.MediaKind;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** Archivo de un reto. El jugador solo conoce el token: la dirección original puede delatar el anime. */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "game_media_asset")
public class MediaAsset {

    @Id
    private UUID token;
    @Column(nullable = false, length = 1000)
    private String sourceUrl;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "varchar(20)")
    private MediaKind kind;
    /** Audio: cuántos segundos se sirven. */
    private Integer clipSeconds;

    public MediaAsset(String sourceUrl, MediaKind kind, Integer clipSeconds) {
        this.token = UUID.randomUUID();
        this.sourceUrl = sourceUrl;
        this.kind = kind;
        this.clipSeconds = clipSeconds;
    }
}

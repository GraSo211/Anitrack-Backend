package com.graso.anitrack.game.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.UUID;

/** Material de un anime para un juego (puede haber varios, uno por {@code variant}), a la espera de revisión o ya revisado. */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "game_material", uniqueConstraints = @UniqueConstraint(columnNames = {"game_type", "anilist_id", "variant"}))
public class GameMaterial {

    @Id
    private UUID id;
    @Enumerated(EnumType.STRING)
    @Column(name = "game_type", nullable = false, columnDefinition = "varchar(20)")
    private GameType gameType;
    @Column(name = "anilist_id", nullable = false)
    private int anilistId;
    @Column(nullable = false)
    private int variant;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "varchar(20)")
    private MaterialStatus status;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;
    private LocalDate lastUsedOn;

    public GameMaterial(GameType gameType, int anilistId, MaterialStatus status, String payload) {
        this(gameType, anilistId, 0, status, payload);
    }

    public GameMaterial(GameType gameType, int anilistId, int variant, MaterialStatus status, String payload) {
        this.id = UUID.randomUUID();
        this.variant = variant;
        this.gameType = gameType;
        this.anilistId = anilistId;
        this.status = status;
        this.payload = payload;
    }

    public void markUsed(LocalDate day) {
        lastUsedOn = day;
    }

    /** Vuelve a estar disponible: al final no salió en ningún reto. */
    public void release() {
        lastUsedOn = null;
    }

    public void changeStatus(MaterialStatus newStatus) {
        status = newStatus;
    }

    public void replacePayload(String newPayload) {
        payload = newPayload;
    }
}

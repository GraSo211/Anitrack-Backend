package com.graso.anitrack.game.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** Respuesta ya procesada: reenviar el mismo requestId devuelve lo mismo sin volver a jugar. */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "game_attempt", uniqueConstraints = @UniqueConstraint(columnNames = {"play_id", "request_id"}))
public class GameAttempt {

    @Id
    private UUID id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "play_id")
    private GamePlay play;
    @Column(name = "request_id", nullable = false)
    private UUID requestId;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String response;

    public GameAttempt(GamePlay play, UUID requestId, String response) {
        this.id = UUID.randomUUID();
        this.play = play;
        this.requestId = requestId;
        this.response = response;
    }
}

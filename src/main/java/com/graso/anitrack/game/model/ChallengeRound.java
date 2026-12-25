package com.graso.anitrack.game.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "game_challenge_round")
public class ChallengeRound {

    @Id
    private UUID id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    private DailyChallenge challenge;
    @Column(name = "round_position")
    private int position;
    @Enumerated(EnumType.STRING)
    @Column(columnDefinition = "varchar(20)")
    private Difficulty difficulty;
    /** Elegida sin que un admin aprobara el material. */
    private boolean automatic;
    /** Anulada porque sus archivos dejaron de cargar: da el puntaje completo a todos. */
    private boolean voided;
    /** Copia del material al armar el reto: los cambios posteriores del banco no lo afectan. */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    ChallengeRound(DailyChallenge challenge, int position, Difficulty difficulty, boolean automatic, String payload) {
        this.id = UUID.randomUUID();
        this.challenge = challenge;
        this.position = position;
        this.difficulty = difficulty;
        this.automatic = automatic;
        this.payload = payload;
    }

    public void replace(boolean newAutomatic, String newPayload) {
        automatic = newAutomatic;
        payload = newPayload;
        voided = false;
    }

    public void markVoided() {
        voided = true;
    }
}

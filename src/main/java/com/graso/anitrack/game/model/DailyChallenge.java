package com.graso.anitrack.game.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Reto de un juego en un día: el mismo para todos. */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "game_daily_challenge", uniqueConstraints = @UniqueConstraint(columnNames = {"game_type", "challenge_day"}))
public class DailyChallenge {

    @Id
    private UUID id;
    @Enumerated(EnumType.STRING)
    @Column(name = "game_type", nullable = false, columnDefinition = "varchar(20)")
    private GameType gameType;
    @Column(name = "challenge_day", nullable = false)
    private LocalDate day;
    /** Último intento fallido de armarlo; solo tiene sentido sin rondas. */
    private Instant checkedAt;

    @OneToMany(mappedBy = "challenge", cascade = CascadeType.ALL, fetch = FetchType.EAGER, orphanRemoval = true)
    @OrderBy("position")
    private List<ChallengeRound> rounds = new ArrayList<>();

    public DailyChallenge(GameType gameType, LocalDate day) {
        this.id = UUID.randomUUID();
        this.gameType = gameType;
        this.day = day;
    }

    public boolean isAvailable() {
        return !rounds.isEmpty();
    }

    public void addRound(Difficulty difficulty, boolean automatic, String payload) {
        addRound(difficulty, automatic, payload, List.of());
    }

    public void addRound(Difficulty difficulty, boolean automatic, String payload, List<UUID> materialIds) {
        rounds.add(new ChallengeRound(this, rounds.size(), difficulty, automatic, payload, materialIds));
    }

    public void markChecked(Instant now) {
        checkedAt = now;
    }
}

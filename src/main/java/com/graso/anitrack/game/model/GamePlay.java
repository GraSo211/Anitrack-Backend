package com.graso.anitrack.game.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "game_play", uniqueConstraints = @UniqueConstraint(columnNames = {"player_id", "challenge_id"}))
public class GamePlay {

    @Id
    private UUID id;
    @ManyToOne(optional = false)
    @JoinColumn(name = "player_id")
    private GamePlayer player;
    @ManyToOne(optional = false)
    @JoinColumn(name = "challenge_id")
    private DailyChallenge challenge;
    private int score;
    private int currentRound;
    /** Estados de las rondas empezadas, en JSON. */
    @Column(columnDefinition = "TEXT")
    private String state;
    private boolean finished;
    private Instant startedAt;
    private Instant finishedAt;

    public GamePlay(GamePlayer player, DailyChallenge challenge, Instant startedAt) {
        this.id = UUID.randomUUID();
        this.player = player;
        this.challenge = challenge;
        this.startedAt = startedAt;
    }

    public void addScore(int points) {
        score += points;
    }

    public void advance() {
        currentRound++;
    }

    public void saveState(String json) {
        state = json;
    }

    public void finish(Instant now) {
        finished = true;
        finishedAt = now;
    }

    public void transferTo(GamePlayer account) {
        player = account;
    }
}

package com.graso.anitrack.game.model;

import java.util.List;

/** Números que definen la dificultad y el puntaje de los juegos. */
public final class GameRules {

    public static final int MAX_SCORE = 10_000;

    public static final int ANIDLE_ATTEMPTS = 10;
    public static final int ANIDLE_PENALTY = 1_000;
    public static final int ANIDLE_TAGS_AFTER = 5;
    public static final int ANIDLE_TAGS = 3;

    /** Lo que vale una ronda de Escena según cuántas pistas se vieron. */
    public static final List<Integer> LEVEL_POINTS = List.of(2_000, 1_500, 1_000, 500);
    /** Lo que vale una ronda de Openings: con el audio, con el video difuminado y con el video nítido. */
    public static final List<Integer> OPENING_POINTS = List.of(2_000, 1_000, 500);
    /** Tope de la canción entera; un opening de televisión dura un minuto y medio. */
    public static final int SONG_SECONDS = 240;
    public static final List<Difficulty> OPENING_ROUNDS = List.of(
            Difficulty.EASY, Difficulty.MEDIUM, Difficulty.MEDIUM, Difficulty.HARD, Difficulty.HARD);
    public static final List<Difficulty> SCENE_ROUNDS = List.of(
            Difficulty.MEDIUM, Difficulty.MEDIUM, Difficulty.HARD, Difficulty.HARD, Difficulty.HARD);

    public static final int PORTRAITS = 4;
    public static final int NAME_POINTS = 400;
    public static final int ANIME_POINTS = 225;
    public static final List<Difficulty> CHARACTER_ROUNDS = List.of(
            Difficulty.EASY, Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD);

    public static final int REPEAT_DAYS = 90;
    /** Margen tras la medianoche para terminar una partida empezada. */
    public static final int GRACE_MINUTES = 60;

    private GameRules() {
    }
}

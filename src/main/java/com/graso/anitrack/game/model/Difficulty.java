package com.graso.anitrack.game.model;

public enum Difficulty {
    EASY(1, 50, 51, 150),
    MEDIUM(51, 150, 151, 300),
    HARD(151, 300, 301, 600);

    private final int from;
    private final int to;
    private final int sceneFrom;
    private final int sceneTo;

    Difficulty(int from, int to, int sceneFrom, int sceneTo) {
        this.from = from;
        this.to = to;
        this.sceneFrom = sceneFrom;
        this.sceneTo = sceneTo;
    }

    /** Dificultad según el puesto de popularidad; {@code null} si el anime es demasiado desconocido para un reto. */
    public static Difficulty of(int popularityRank) {
        for (Difficulty difficulty : values()) {
            if (popularityRank >= difficulty.from && popularityRank <= difficulty.to) {
                return difficulty;
            }
        }
        return null;
    }

    /**
     * Dificultad en Escena, con animes menos conocidos que en los otros juegos.
     *
     * @param franchiseRank puesto del anime más popular de la franquicia: una temporada poco vista de una
     *                      serie famosa se reconoce igual de fácil
     * @return {@code null} si es demasiado conocido o demasiado desconocido
     */
    public static Difficulty ofScene(int franchiseRank) {
        for (Difficulty difficulty : values()) {
            if (franchiseRank >= difficulty.sceneFrom && franchiseRank <= difficulty.sceneTo) {
                return difficulty;
            }
        }
        return null;
    }
}

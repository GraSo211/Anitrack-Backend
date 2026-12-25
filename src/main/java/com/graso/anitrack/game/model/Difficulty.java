package com.graso.anitrack.game.model;

public enum Difficulty {
    EASY(1, 50),
    MEDIUM(51, 150),
    HARD(151, 300);

    private final int from;
    private final int to;

    Difficulty(int from, int to) {
        this.from = from;
        this.to = to;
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
}

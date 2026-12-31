package com.graso.anitrack.game.model;

public enum Difficulty {
    EASY(1, 50, 51, 150),
    MEDIUM(51, 150, 151, 300),
    HARD(151, 300, 301, 600);

    private final int from;
    private final int to;
    private final int franchiseFrom;
    private final int franchiseTo;

    Difficulty(int from, int to, int franchiseFrom, int franchiseTo) {
        this.from = from;
        this.to = to;
        this.franchiseFrom = franchiseFrom;
        this.franchiseTo = franchiseTo;
    }

    /** Dificultad según el puesto de popularidad del propio anime (Anidle); {@code null} si el anime es demasiado desconocido para un reto. */
    public static Difficulty of(int popularityRank) {
        for (Difficulty difficulty : values()) {
            if (popularityRank >= difficulty.from && popularityRank <= difficulty.to) {
                return difficulty;
            }
        }
        return null;
    }

    /**
     * Dificultad en Escena, Personajes y Openings: sin las 50 franquicias más conocidas, que se reconocen al instante.
     *
     * @param franchiseRank puesto del anime más popular de la franquicia: una temporada poco vista de una
     *                      serie famosa se reconoce igual de fácil
     * @return {@code null} si es demasiado conocido o demasiado desconocido
     */
    public static Difficulty ofFranchise(int franchiseRank) {
        for (Difficulty difficulty : values()) {
            if (franchiseRank >= difficulty.franchiseFrom && franchiseRank <= difficulty.franchiseTo) {
                return difficulty;
            }
        }
        return null;
    }
}

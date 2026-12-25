package com.graso.anitrack.game.model;

public enum GameType {
    SCENE("escena"),
    CHARACTERS("personajes"),
    OPENING("openings"),
    ANIDLE("anidle");

    private final String slug;

    GameType(String slug) {
        this.slug = slug;
    }

    public String slug() {
        return slug;
    }

    public static GameType fromSlug(String slug) {
        for (GameType type : values()) {
            if (type.slug.equals(slug)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Juego desconocido");
    }
}

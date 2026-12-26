package com.graso.anitrack.game.engine;

public final class TitleMask {

    private TitleMask() {
    }

    /** Deja la primera letra de cada palabra, los números y los signos; oculta el resto. */
    public static String mask(String title) {
        StringBuilder masked = new StringBuilder();
        boolean insideWord = false;
        for (int codePoint : title.codePoints().toArray()) {
            boolean letter = Character.isLetter(codePoint);
            if (letter && insideWord) {
                masked.append('_');
            } else {
                masked.appendCodePoint(codePoint);
            }
            insideWord = letter;
        }
        return masked.toString();
    }
}

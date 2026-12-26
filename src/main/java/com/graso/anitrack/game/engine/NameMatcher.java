package com.graso.anitrack.game.engine;

import com.graso.anitrack.game.catalog.TextNormalizer;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Decide si lo que escribió el jugador nombra a un personaje, sin exigir ortografía perfecta. */
public final class NameMatcher {

    private static final int TYPO_MIN_LENGTH = 5;

    private NameMatcher() {
    }

    public static boolean matches(String answer, String fullName, List<String> alternatives) {
        List<String> given = parts(answer);
        return !given.isEmpty() && Stream.concat(Stream.of(fullName), alternatives.stream())
                .anyMatch(name -> matchesName(given, parts(name)));
    }

    private static boolean matchesName(List<String> given, List<String> name) {
        if (name.isEmpty()) {
            return false;
        }
        if (similar(String.join("", given), String.join("", name))) {
            return true;
        }
        // cada palabra debe corresponder a otra parte del nombre, en cualquier orden
        List<String> remaining = new ArrayList<>(name);
        for (String word : given) {
            String found = remaining.stream().filter(part -> similar(word, part)).findFirst().orElse(null);
            if (found == null) {
                return false;
            }
            remaining.remove(found);
        }
        // una inicial o partícula suelta ("D", "of") no alcanza, salvo que sea el nombre de pila ("L")
        return given.stream().anyMatch(word -> word.length() > 2 || similar(word, name.get(0)));
    }

    private static boolean similar(String given, String expected) {
        return given.equals(expected) || (expected.length() >= TYPO_MIN_LENGTH && withinOneEdit(given, expected));
    }

    private static boolean withinOneEdit(String a, String b) {
        String shorter = a.length() <= b.length() ? a : b;
        String longer = a.length() <= b.length() ? b : a;
        if (longer.length() - shorter.length() > 1) {
            return false;
        }
        int i = 0;
        while (i < shorter.length() && shorter.charAt(i) == longer.charAt(i)) {
            i++;
        }
        int skip = shorter.length() == longer.length() ? 1 : 0;
        return shorter.substring(Math.min(i + skip, shorter.length())).equals(longer.substring(Math.min(i + 1, longer.length())));
    }

    /** Palabras del nombre; las vocales largas japonesas se escriben de varias formas (Tōru, Touru, Tooru). */
    private static List<String> parts(String text) {
        String normalized = TextNormalizer.normalize(text).replaceAll("ou|oo", "o").replace("uu", "u");
        return normalized.isEmpty() ? List.of() : List.of(normalized.split(" "));
    }
}

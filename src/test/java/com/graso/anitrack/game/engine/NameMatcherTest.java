package com.graso.anitrack.game.engine;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NameMatcherTest {

    @ParameterizedTest
    @CsvSource({
            "levi, Levi Ackerman", "Ackerman, Levi Ackerman", "ackerman levi, Levi Ackerman", "Levi Akerman, Levi Ackerman",
            "leviackerman, Levi Ackerman", "Toru, Tōru Oikawa", "Tooru Oikawa, Tōru Oikawa", "Oikawa Touru, Tōru Oikawa",
            "L, L Lawliet", "luffy, Monkey D. Luffy", "monkey luffy, Monkey D. Luffy", "Édward, Edward Elric",
            "リヴァイ, リヴァイ", "c.c., C.C."
    })
    void accepts(String answer, String name) {
        assertThat(NameMatcher.matches(answer, name, List.of())).isTrue();
    }

    @ParameterizedTest
    @CsvSource(value = {
            "Lev, Levi Ackerman", "L, Levi Ackerman", "D, Monkey D. Luffy", "Levi Smith, Levi Ackerman", "Eren, Erwin Smith",
            "'', Levi Ackerman", "'  ', Levi Ackerman", "'!!', Levi Ackerman", "Mikasa Ackerman, Levi Ackerman", "of, King of Curses"
    })
    void rejects(String answer, String name) {
        assertThat(NameMatcher.matches(answer, name, List.of())).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"Kira", "kira"})
    void acceptsAlternativeNames(String answer) {
        assertThat(NameMatcher.matches(answer, "Light Yagami", List.of("Kira"))).isTrue();
    }
}

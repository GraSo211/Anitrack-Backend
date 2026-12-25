package com.graso.anitrack.game.catalog;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TextNormalizerTest {

    @Test
    void removesAccentsMacronsPunctuationAndExtraSpaces() {
        assertThat(TextNormalizer.normalize("Tōru  Hagakuré!")).isEqualTo("toru hagakure");
        assertThat(TextNormalizer.normalize(null)).isEmpty();
    }

    @Test
    void keepsNonLatinLetters() {
        assertThat(TextNormalizer.normalize("紅蓮華!")).isEqualTo("紅蓮華");
    }
}

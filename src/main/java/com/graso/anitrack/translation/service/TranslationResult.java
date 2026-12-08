package com.graso.anitrack.translation.service;

import java.util.Optional;

/**
 * Resultado de pedir la traducción de una descripción.
 *
 * @param translatedHtml la traducción vigente (corresponde al original actual), o null
 * @param pending        true si todavía no hay traducción pero puede haberla pronto (en curso,
 *                       DeepL pausado o con error). False si está lista o si nunca la habrá
 *                       (traducción desactivada, descripción vacía).
 */
public record TranslationResult(String translatedHtml, boolean pending) {

    public static TranslationResult translated(String html) {
        return new TranslationResult(html, false);
    }

    public static TranslationResult pendingResult() {
        return new TranslationResult(null, true);
    }

    public static TranslationResult unavailable() {
        return new TranslationResult(null, false);
    }

    public Optional<String> translation() {
        return Optional.ofNullable(translatedHtml);
    }
}

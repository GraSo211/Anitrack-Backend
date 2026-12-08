package com.graso.anitrack.translation.service;

import com.graso.anitrack.translation.client.DeepLClient;
import com.graso.anitrack.translation.model.DescriptionTranslation;
import com.graso.anitrack.translation.repository.DescriptionTranslationRepository;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

@Slf4j
@Service
public class DescriptionTranslationService {

    /** Tras agotar la cuota (456) o con clave inválida (403) no tiene sentido seguir llamando a DeepL. */
    private static final Duration PAUSE_ON_QUOTA_OR_AUTH_ERROR = Duration.ofHours(1);
    private static final Duration PAUSE_ON_RATE_LIMIT = Duration.ofMinutes(1);

    private final DeepLClient deepLClient;
    private final DescriptionTranslationRepository repository;
    private final Clock clock;

    private volatile Instant pausedUntil = Instant.MIN;

    @Autowired
    public DescriptionTranslationService(DeepLClient deepLClient, DescriptionTranslationRepository repository) {
        this(deepLClient, repository, Clock.systemUTC());
    }

    DescriptionTranslationService(DeepLClient deepLClient, DescriptionTranslationRepository repository, Clock clock) {
        this.deepLClient = deepLClient;
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * Devuelve la descripción traducida, o vacío si no hay traducción disponible
     * (DeepL desactivado o falló sin traducción previa). Nunca lanza: ante cualquier
     * problema el llamador muestra el original.
     */
    public Optional<String> translate(int animeId, String originalHtml) {
        if (!deepLClient.isEnabled() || originalHtml == null || originalHtml.isBlank()) {
            return Optional.empty();
        }

        String hash = hash(deepLClient.getTargetLang() + "\n" + originalHtml);
        Optional<DescriptionTranslation> stored = findStored(animeId);

        if (stored.isPresent() && stored.get().getSourceHash().equals(hash)) {
            return Optional.of(stored.get().getTranslatedHtml());
        }

        // Si no se puede traducir ahora, una traducción vieja sigue siendo mejor que el inglés.
        Optional<String> fallback = stored.map(DescriptionTranslation::getTranslatedHtml);

        if (clock.instant().isBefore(pausedUntil)) {
            return fallback;
        }

        String translated;
        try {
            translated = Jsoup.clean(deepLClient.translateHtml(originalHtml), Safelist.basic());
        } catch (WebClientResponseException e) {
            handleHttpError(animeId, e);
            return fallback;
        } catch (RuntimeException e) {
            log.warn("No se pudo traducir la descripción del anime {}: {}", animeId, e.toString());
            return fallback;
        }

        save(new DescriptionTranslation(animeId, hash, translated, LocalDateTime.now(clock)));
        return Optional.of(translated);
    }

    private Optional<DescriptionTranslation> findStored(int animeId) {
        try {
            return repository.findById(animeId);
        } catch (DataAccessException e) {
            log.warn("No se pudo leer la traducción del anime {}: {}", animeId, e.toString());
            return Optional.empty();
        }
    }

    private void save(DescriptionTranslation translation) {
        try {
            repository.save(translation);
        } catch (DataAccessException e) {
            // Dos requests simultáneas del mismo anime: una de las dos gana, la traducción es la misma.
            log.debug("No se guardó la traducción del anime {}: {}", translation.getAnimeId(), e.toString());
        }
    }

    private void handleHttpError(int animeId, WebClientResponseException e) {
        int status = e.getStatusCode().value();
        if (status == 456 || status == 403) {
            pausedUntil = clock.instant().plus(PAUSE_ON_QUOTA_OR_AUTH_ERROR);
            log.error("DeepL respondió {} ({}): se pausan las traducciones por {}",
                    status, status == 456 ? "cuota agotada" : "clave inválida", PAUSE_ON_QUOTA_OR_AUTH_ERROR);
        } else if (status == 429) {
            pausedUntil = clock.instant().plus(PAUSE_ON_RATE_LIMIT);
            log.warn("DeepL respondió 429: se pausan las traducciones por {}", PAUSE_ON_RATE_LIMIT);
        } else {
            log.warn("DeepL respondió {} al traducir el anime {}", status, animeId);
        }
    }

    private static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

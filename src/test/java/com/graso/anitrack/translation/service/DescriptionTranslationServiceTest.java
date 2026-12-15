package com.graso.anitrack.translation.service;

import com.graso.anitrack.translation.client.TranslationClient;
import com.graso.anitrack.translation.client.TranslationProviderException;
import com.graso.anitrack.translation.client.TranslationProviderException.Reason;
import com.graso.anitrack.translation.model.DescriptionTranslation;
import com.graso.anitrack.translation.repository.DescriptionTranslationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.web.reactive.function.client.WebClientRequestException;

import java.net.URI;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class DescriptionTranslationServiceTest {

    private static final int ANIME_ID = 21;
    private static final String ORIGINAL = "A boy <i>wants</i> to be king.<br>";

    private final TranslationClient deepL = mock(TranslationClient.class);
    private final DescriptionTranslationRepository repository = mock(DescriptionTranslationRepository.class);
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-07T12:00:00Z"));
    /** Corre las traducciones en el mismo hilo para que los tests sean deterministas. */
    private final DescriptionTranslationService service =
            new DescriptionTranslationService(deepL, repository, Runnable::run, clock);

    @BeforeEach
    void setUp() {
        when(deepL.isEnabled()).thenReturn(true);
        when(deepL.getTargetLang()).thenReturn("ES");
        when(repository.findById(ANIME_ID)).thenReturn(Optional.empty());
    }

    @Test
    void translatesAndStoresWhenNothingStored() {
        when(deepL.translateHtml(ORIGINAL)).thenReturn("Un chico <i>quiere</i> ser rey.<br>");

        TranslationResult result = service.translate(ANIME_ID, ORIGINAL);

        assertThat(result.translation()).contains("Un chico <i>quiere</i> ser rey.<br>");
        assertThat(result.pending()).isFalse();
        ArgumentCaptor<DescriptionTranslation> saved = ArgumentCaptor.forClass(DescriptionTranslation.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getAnimeId()).isEqualTo(ANIME_ID);
        assertThat(saved.getValue().getSourceHash()).hasSize(64);
    }

    @Test
    void reusesStoredTranslationWithoutCallingDeepL() {
        when(deepL.translateHtml(ORIGINAL)).thenReturn("Traducido");
        service.translate(ANIME_ID, ORIGINAL);
        ArgumentCaptor<DescriptionTranslation> saved = ArgumentCaptor.forClass(DescriptionTranslation.class);
        verify(repository).save(saved.capture());
        when(repository.findById(ANIME_ID)).thenReturn(Optional.of(saved.getValue()));

        assertThat(service.translate(ANIME_ID, ORIGINAL).translation()).contains("Traducido");
        verify(deepL, times(1)).translateHtml(anyString());
    }

    @Test
    void retranslatesWhenOriginalChanged() {
        when(repository.findById(ANIME_ID)).thenReturn(Optional.of(
                new DescriptionTranslation(ANIME_ID, "hash-viejo", "Vieja", LocalDateTime.now())));
        when(deepL.translateHtml(ORIGINAL)).thenReturn("Nueva");

        assertThat(service.translate(ANIME_ID, ORIGINAL).translation()).contains("Nueva");
        verify(repository).save(any());
    }

    @Test
    void sanitizesDeepLOutput() {
        when(deepL.translateHtml(ORIGINAL)).thenReturn("Hola<script>alert(1)</script>");

        assertThat(service.translate(ANIME_ID, ORIGINAL).translation()).contains("Hola");
    }

    @Test
    void returnsEmptyWhenDisabled() {
        when(deepL.isEnabled()).thenReturn(false);

        assertThat(service.translate(ANIME_ID, ORIGINAL).translation()).isEmpty();
        verifyNoInteractions(repository);
        verify(deepL, never()).translateHtml(anyString());
    }

    @Test
    void returnsEmptyForBlankDescription() {
        assertThat(service.translate(ANIME_ID, null).translation()).isEmpty();
        assertThat(service.translate(ANIME_ID, "  ").translation()).isEmpty();
        verify(deepL, never()).translateHtml(anyString());
    }

    @Test
    void doesNotServeStaleTranslationWhenDeepLFails() {
        when(repository.findById(ANIME_ID)).thenReturn(Optional.of(
                new DescriptionTranslation(ANIME_ID, "hash-viejo", "Vieja", LocalDateTime.now())));
        when(deepL.translateHtml(ORIGINAL)).thenThrow(new RuntimeException("boom"));

        TranslationResult result = service.translate(ANIME_ID, ORIGINAL);

        assertThat(result.translation()).isEmpty();
        assertThat(result.pending()).isTrue();
        verify(repository, never()).save(any());
    }

    @Test
    void keepsLineBreaksAsDeepLReturnsThem() {
        when(deepL.translateHtml(ORIGINAL)).thenReturn("Linea uno.<br><br>Linea dos");

        assertThat(service.translate(ANIME_ID, ORIGINAL).translation()).contains("Linea uno.<br><br>Linea dos");
    }

    @Test
    void pausesBrieflyWhenDeepLIsUnreachable() {
        when(deepL.translateHtml(ORIGINAL)).thenThrow(new WebClientRequestException(
                new java.net.ConnectException("refused"), HttpMethod.POST, URI.create("https://api.deepl.com"),
                HttpHeaders.EMPTY));

        assertThat(service.translate(ANIME_ID, ORIGINAL).pending()).isTrue();
        assertThat(service.translate(ANIME_ID, ORIGINAL).pending()).isTrue();
        verify(deepL, times(1)).translateHtml(anyString());

        clock.advance(Duration.ofSeconds(31));
        service.translate(ANIME_ID, ORIGINAL);
        verify(deepL, times(2)).translateHtml(anyString());
    }

    @Test
    void pausesBrieflyOnTimeout() {
        when(deepL.translateHtml(ORIGINAL)).thenThrow(
                new IllegalStateException("Timeout on blocking read", new java.util.concurrent.TimeoutException()));

        service.translate(ANIME_ID, ORIGINAL);
        service.translate(ANIME_ID, ORIGINAL);
        verify(deepL, times(1)).translateHtml(anyString());
    }

    @Test
    void returnsPendingWithoutWaitingWhenTranslationIsSlow() {
        Executor neverRuns = task -> { };
        DescriptionTranslationService slow = new DescriptionTranslationService(deepL, repository, neverRuns, clock);

        long start = System.nanoTime();
        TranslationResult result = slow.translate(ANIME_ID, ORIGINAL);

        assertThat(result.pending()).isTrue();
        assertThat(result.translation()).isEmpty();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));
    }

    @Test
    void disabledTranslationIsNotPending() {
        when(deepL.isEnabled()).thenReturn(false);

        assertThat(service.translate(ANIME_ID, ORIGINAL).pending()).isFalse();
    }

    @Test
    void servesOriginalAsFinalWhenQuotaIsExceeded() {
        when(deepL.translateHtml(ORIGINAL)).thenThrow(providerError(Reason.QUOTA_EXCEEDED));

        TranslationResult first = service.translate(ANIME_ID, ORIGINAL);
        TranslationResult second = service.translate(ANIME_ID, ORIGINAL);

        assertThat(first.translation()).isEmpty();
        assertThat(first.pending()).isFalse();
        assertThat(second.translation()).isEmpty();
        assertThat(second.pending()).isFalse();
        verify(deepL, times(1)).translateHtml(anyString());
    }

    @Test
    void stillServesStoredTranslationsWhileQuotaIsExceeded() {
        when(deepL.translateHtml(ORIGINAL)).thenReturn("Traducido");
        service.translate(ANIME_ID, ORIGINAL);
        ArgumentCaptor<DescriptionTranslation> saved = ArgumentCaptor.forClass(DescriptionTranslation.class);
        verify(repository).save(saved.capture());

        int otherId = 22;
        when(repository.findById(otherId)).thenReturn(Optional.empty());
        when(deepL.translateHtml("Other")).thenThrow(providerError(Reason.QUOTA_EXCEEDED));
        service.translate(otherId, "Other");

        when(repository.findById(ANIME_ID)).thenReturn(Optional.of(saved.getValue()));
        assertThat(service.translate(ANIME_ID, ORIGINAL).translation()).contains("Traducido");
    }

    @Test
    void triesDeepLAgainADayAfterQuotaExceeded() {
        when(deepL.translateHtml(ORIGINAL)).thenThrow(providerError(Reason.QUOTA_EXCEEDED));
        service.translate(ANIME_ID, ORIGINAL);

        clock.advance(Duration.ofHours(23));
        service.translate(ANIME_ID, ORIGINAL);
        verify(deepL, times(1)).translateHtml(anyString());

        clock.advance(Duration.ofHours(1).plusSeconds(1));
        reset(deepL);
        when(deepL.isEnabled()).thenReturn(true);
        when(deepL.getTargetLang()).thenReturn("ES");
        when(deepL.translateHtml(ORIGINAL)).thenReturn("Ok");

        assertThat(service.translate(ANIME_ID, ORIGINAL).translation()).contains("Ok");
    }

    @Test
    void pausesAnHourOnInvalidKey() {
        when(deepL.translateHtml(ORIGINAL)).thenThrow(providerError(Reason.INVALID_KEY));

        assertThat(service.translate(ANIME_ID, ORIGINAL).pending()).isTrue();
        service.translate(ANIME_ID, ORIGINAL);
        verify(deepL, times(1)).translateHtml(anyString());

        clock.advance(Duration.ofHours(1).plusSeconds(1));
        service.translate(ANIME_ID, ORIGINAL);
        verify(deepL, times(2)).translateHtml(anyString());
    }

    @Test
    void stillReturnsTranslationWhenSaveFails() {
        when(deepL.translateHtml(ORIGINAL)).thenReturn("Traducido");
        when(repository.save(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("dup"));

        assertThat(service.translate(ANIME_ID, ORIGINAL).translation()).contains("Traducido");
    }

    private static TranslationProviderException providerError(Reason reason) {
        return new TranslationProviderException(reason, 0, "error de prueba");
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}

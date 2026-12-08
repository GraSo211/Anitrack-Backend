package com.graso.anitrack.translation.service;

import com.graso.anitrack.translation.client.DeepLClient;
import com.graso.anitrack.translation.model.DescriptionTranslation;
import com.graso.anitrack.translation.repository.DescriptionTranslationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class DescriptionTranslationServiceTest {

    private static final int ANIME_ID = 21;
    private static final String ORIGINAL = "A boy <i>wants</i> to be king.<br>";

    private final DeepLClient deepL = mock(DeepLClient.class);
    private final DescriptionTranslationRepository repository = mock(DescriptionTranslationRepository.class);
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-07T12:00:00Z"));
    private final DescriptionTranslationService service = new DescriptionTranslationService(deepL, repository, clock);

    @BeforeEach
    void setUp() {
        when(deepL.isEnabled()).thenReturn(true);
        when(deepL.getTargetLang()).thenReturn("ES");
        when(repository.findById(ANIME_ID)).thenReturn(Optional.empty());
    }

    @Test
    void translatesAndStoresWhenNothingStored() {
        when(deepL.translateHtml(ORIGINAL)).thenReturn("Un chico <i>quiere</i> ser rey.<br>");

        Optional<String> result = service.translate(ANIME_ID, ORIGINAL);

        assertThat(result).hasValueSatisfying(text ->
                assertThat(text).isEqualToIgnoringNewLines("Un chico <i>quiere</i> ser rey.<br>"));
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

        Optional<String> second = service.translate(ANIME_ID, ORIGINAL);

        assertThat(second).contains("Traducido");
        verify(deepL, times(1)).translateHtml(anyString());
    }

    @Test
    void retranslatesWhenOriginalChanged() {
        when(repository.findById(ANIME_ID)).thenReturn(Optional.of(
                new DescriptionTranslation(ANIME_ID, "hash-viejo", "Vieja", LocalDateTime.now())));
        when(deepL.translateHtml(ORIGINAL)).thenReturn("Nueva");

        assertThat(service.translate(ANIME_ID, ORIGINAL)).contains("Nueva");
        verify(repository).save(any());
    }

    @Test
    void sanitizesDeepLOutput() {
        when(deepL.translateHtml(ORIGINAL)).thenReturn("Hola<script>alert(1)</script>");

        assertThat(service.translate(ANIME_ID, ORIGINAL)).contains("Hola");
    }

    @Test
    void returnsEmptyWhenDisabled() {
        when(deepL.isEnabled()).thenReturn(false);

        assertThat(service.translate(ANIME_ID, ORIGINAL)).isEmpty();
        verifyNoInteractions(repository);
        verify(deepL, never()).translateHtml(anyString());
    }

    @Test
    void returnsEmptyForBlankDescription() {
        assertThat(service.translate(ANIME_ID, null)).isEmpty();
        assertThat(service.translate(ANIME_ID, "  ")).isEmpty();
        verify(deepL, never()).translateHtml(anyString());
    }

    @Test
    void fallsBackToStaleTranslationWhenDeepLFails() {
        when(repository.findById(ANIME_ID)).thenReturn(Optional.of(
                new DescriptionTranslation(ANIME_ID, "hash-viejo", "Vieja", LocalDateTime.now())));
        when(deepL.translateHtml(ORIGINAL)).thenThrow(new RuntimeException("timeout"));

        assertThat(service.translate(ANIME_ID, ORIGINAL)).contains("Vieja");
        verify(repository, never()).save(any());
    }

    @Test
    void pausesAfterQuotaExceededAndResumesLater() {
        when(deepL.translateHtml(ORIGINAL)).thenThrow(httpError(456));

        assertThat(service.translate(ANIME_ID, ORIGINAL)).isEmpty();
        assertThat(service.translate(ANIME_ID, ORIGINAL)).isEmpty();
        verify(deepL, times(1)).translateHtml(anyString());

        clock.advance(Duration.ofHours(1).plusSeconds(1));
        reset(deepL);
        when(deepL.isEnabled()).thenReturn(true);
        when(deepL.getTargetLang()).thenReturn("ES");
        when(deepL.translateHtml(ORIGINAL)).thenReturn("Ok");

        assertThat(service.translate(ANIME_ID, ORIGINAL)).contains("Ok");
    }

    @Test
    void stillReturnsTranslationWhenSaveFails() {
        when(deepL.translateHtml(ORIGINAL)).thenReturn("Traducido");
        when(repository.save(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("dup"));

        assertThat(service.translate(ANIME_ID, ORIGINAL)).contains("Traducido");
    }

    private static WebClientResponseException httpError(int status) {
        return WebClientResponseException.create(status, "error", HttpHeaders.EMPTY, new byte[0], null);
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

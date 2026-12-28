package com.graso.anitrack.game;

import com.graso.anitrack.game.catalog.CatalogRefresher;
import com.graso.anitrack.game.challenge.ChallengeService;
import com.graso.anitrack.game.material.MaterialService;
import com.graso.anitrack.game.media.MediaService;
import com.graso.anitrack.game.model.ChallengeRound;
import com.graso.anitrack.game.model.GameType;
import com.graso.anitrack.game.play.PlayCloser;
import com.graso.anitrack.game.repository.DailyChallengeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "anitrack.games.enabled", havingValue = "true", matchIfMissing = true)
public class GameScheduler {

    private static final String ZONE = "${anitrack.games.zone:America/Argentina/Buenos_Aires}";
    private static final int DAILY_MATERIAL = 40;
    private static final long MATERIAL_PAUSE_MS = 1000;

    private final CatalogRefresher catalogRefresher;
    private final MaterialService materialService;
    private final ChallengeService challengeService;
    private final PlayCloser playCloser;
    private final MediaService mediaService;
    private final DailyChallengeRepository challengeRepository;
    private final GameClock clock;
    private final AtomicBoolean outdatedChecked = new AtomicBoolean();

    /** Primer arranque: sin catálogo no hay juegos. Deja armados los retos de hoy para que nadie espere. */
    @Scheduled(initialDelay = 5_000, fixedDelay = 300_000)
    public void prepareToday() {
        AtomicBoolean firstLoad = new AtomicBoolean();
        run("carga inicial del catálogo", () -> {
            if (catalogRefresher.isEmpty()) {
                catalogRefresher.loadSeed();
                firstLoad.set(true);
            }
        });
        if (catalogRefresher.isEmpty()) {
            return; // falló: se reintenta en unos minutos
        }
        prepare(clock.today());
        warm(clock.today());
        warm(clock.today().plusDays(1)); // los videos tardan en prepararse: que estén listos a medianoche
        if (outdatedChecked.compareAndSet(false, true)) {
            refreshOutdated();
        }
        if (firstLoad.get()) {
            collectAll(); // tarda varios minutos: después de que ya se pueda jugar
        }
    }

    @Scheduled(cron = "0 0 4 * * MON", zone = ZONE)
    public void refreshCatalog() {
        run("actualización del catálogo", catalogRefresher::refresh);
    }

    @Scheduled(cron = "0 0 5 * * *", zone = ZONE)
    public void collectMaterial() {
        refreshOutdated(); // lo que no se pudo al arrancar
        collectAll();
    }

    @Scheduled(cron = "0 0 18 * * *", zone = ZONE)
    public void prepareTomorrow() {
        prepare(clock.today().plusDays(1));
    }

    private void warm(LocalDate day) {
        run("archivos del " + day, () -> mediaService.warm(challengeRepository.findByDay(day).stream()
                .flatMap(c -> c.getRounds().stream()).map(ChallengeRound::getPayload).toList()));
    }

    private void refreshOutdated() {
        for (GameType type : GameType.values()) {
            run("material anterior de " + type, () -> materialService.refreshOutdated(type, MATERIAL_PAUSE_MS));
        }
    }

    private void prepare(LocalDate day) {
        for (GameType type : GameType.values()) {
            run("reto de " + type, () -> challengeService.getOrCreate(type, day));
        }
    }

    /** Después del margen para terminar las partidas del día anterior. */
    @Scheduled(cron = "0 5 1 * * *", zone = ZONE)
    public void closePreviousDays() {
        run("cierre del día", playCloser::closePreviousDays);
    }

    private void collectAll() {
        for (GameType type : GameType.values()) {
            run("material de " + type, () -> materialService.collect(type, DAILY_MATERIAL, MATERIAL_PAUSE_MS));
        }
    }

    private static void run(String task, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            log.error("Falló la tarea de juegos: {}", task, e);
        }
    }
}

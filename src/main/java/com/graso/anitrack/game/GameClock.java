package com.graso.anitrack.game;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.graso.anitrack.game.model.GameRules;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Día de juego: cambia a medianoche en la zona configurada, no en la del servidor. */
@Component
public class GameClock {

    private final Clock clock;
    private final ZoneId zone;

    public GameClock(Clock clock, @Value("${anitrack.games.zone:America/Argentina/Buenos_Aires}") String zone) {
        this.clock = clock;
        this.zone = ZoneId.of(zone);
    }

    public Instant now() {
        return clock.instant();
    }

    public LocalDate today() {
        return LocalDate.ofInstant(now(), zone);
    }

    public Instant nextReset() {
        return startOf(today().plusDays(1));
    }

    /** Después de medianoche todavía se pueden terminar las partidas de ayer. */
    public boolean isGracePeriod() {
        return !now().isAfter(startOf(today()).plus(Duration.ofMinutes(GameRules.GRACE_MINUTES)));
    }

    public Instant startOf(LocalDate day) {
        return day.atStartOfDay(zone).toInstant();
    }
}

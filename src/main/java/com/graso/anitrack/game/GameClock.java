package com.graso.anitrack.game;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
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

    public Instant startOf(LocalDate day) {
        return day.atStartOfDay(zone).toInstant();
    }
}

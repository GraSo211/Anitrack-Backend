package com.graso.anitrack.game.ranking;

import java.time.LocalDate;

public enum RankingPeriod {
    TODAY("hoy"),
    MONTH("mes"),
    TOTAL("total");

    private final String slug;

    RankingPeriod(String slug) {
        this.slug = slug;
    }

    public static RankingPeriod fromSlug(String slug) {
        for (RankingPeriod period : values()) {
            if (period.slug.equals(slug)) {
                return period;
            }
        }
        throw new IllegalArgumentException("Período desconocido");
    }

    LocalDate from(LocalDate today) {
        return switch (this) {
            case TODAY -> today;
            case MONTH -> today.withDayOfMonth(1);
            case TOTAL -> LocalDate.of(2000, 1, 1);
        };
    }
}

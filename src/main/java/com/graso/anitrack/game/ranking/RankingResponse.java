package com.graso.anitrack.game.ranking;

import java.util.List;

/** @param me mi puesto, aunque no esté entre los primeros; {@code null} si no participo */
public record RankingResponse(List<RankingEntry> entries, RankingEntry me) {
}

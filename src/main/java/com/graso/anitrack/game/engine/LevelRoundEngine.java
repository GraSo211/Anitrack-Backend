package com.graso.anitrack.game.engine;

import com.graso.anitrack.game.catalog.CatalogOption;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.model.CatalogAnime;
import com.graso.anitrack.game.model.GameRules;

import java.util.List;

/** Rondas en las que cada fallo o pista revela algo más y baja el valor (Escena y Openings). */
abstract class LevelRoundEngine implements GameEngine {

    private static final int LAST_LEVEL = GameRules.LEVEL_POINTS.size() - 1;
    private static final int YEAR_LEVEL = 2;

    protected final CatalogService catalog;

    protected LevelRoundEngine(CatalogService catalog) {
        this.catalog = catalog;
    }

    protected abstract int animeId(String payload);

    @Override
    public int maxPoints() {
        return GameRules.LEVEL_POINTS.get(0);
    }

    @Override
    public StepResult submit(String payload, RoundState state, Submission submission) {
        if (submission.clue()) {
            if (state.level() == LAST_LEVEL) {
                throw new IllegalArgumentException("No quedan pistas");
            }
            return new StepResult(state.nextLevel(), false);
        }
        if (submission.animeId() == null) {
            throw new IllegalArgumentException("Elegí un anime de la lista");
        }
        int guess = catalog.require(submission.animeId()).getAnilistId();
        if (state.guesses().contains(guess)) {
            throw new IllegalArgumentException("Ya probaste ese anime");
        }
        RoundState next = state.withGuess(guess);
        if (catalog.sameFranchise(guess, animeId(payload))) {
            return new StepResult(next.close(pointsAvailable(state)), true);
        }
        return new StepResult(state.level() == LAST_LEVEL ? next.close(0) : next.nextLevel(), false);
    }

    protected CatalogAnime anime(String payload) {
        return catalog.require(animeId(payload));
    }

    protected static int pointsAvailable(RoundState state) {
        return GameRules.LEVEL_POINTS.get(state.level());
    }

    protected List<CatalogOption> guesses(RoundState state) {
        return state.guesses().stream().map(id -> CatalogOption.from(catalog.require(id))).toList();
    }

    protected Integer year(String payload, RoundState state) {
        return state.level() >= YEAR_LEVEL ? anime(payload).getYear() : null;
    }

    protected String titleMask(String payload, RoundState state) {
        return isLastLevel(state) ? TitleMask.mask(anime(payload).title()) : null;
    }

    protected static boolean isLastLevel(RoundState state) {
        return state.level() == LAST_LEVEL;
    }
}

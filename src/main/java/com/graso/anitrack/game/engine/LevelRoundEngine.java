package com.graso.anitrack.game.engine;

import com.graso.anitrack.game.catalog.CatalogOption;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.model.CatalogAnime;

import java.util.List;

/** Rondas en las que cada fallo o pista revela algo más y baja el valor (Escena y Openings). */
abstract class LevelRoundEngine implements GameEngine {

    protected final CatalogService catalog;

    protected LevelRoundEngine(CatalogService catalog) {
        this.catalog = catalog;
    }

    protected abstract int animeId(String payload);

    /** Lo que vale la ronda en cada nivel. */
    protected abstract List<Integer> levelPoints();

    @Override
    public int maxPoints() {
        return levelPoints().get(0);
    }

    @Override
    public StepResult submit(String payload, RoundState state, Submission submission) {
        if (submission.clue()) {
            if (isLastLevel(state)) {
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
        return new StepResult(isLastLevel(state) ? next.close(0) : next.nextLevel(), false);
    }

    protected CatalogAnime anime(String payload) {
        return catalog.require(animeId(payload));
    }

    protected int pointsAvailable(RoundState state) {
        return levelPoints().get(level(state));
    }

    protected List<CatalogOption> guesses(RoundState state) {
        return state.guesses().stream().map(id -> CatalogOption.from(catalog.require(id))).toList();
    }

    protected Integer year(String payload, RoundState state) {
        return level(state) >= lastLevel() - 1 ? anime(payload).getYear() : null;
    }

    protected String titleMask(String payload, RoundState state) {
        return isLastLevel(state) ? TitleMask.mask(anime(payload).title()) : null;
    }

    protected boolean isLastLevel(RoundState state) {
        return level(state) == lastLevel();
    }

    /** Una partida guardada cuando el juego tenía más niveles queda en el último. */
    protected int level(RoundState state) {
        return Math.min(state.level(), lastLevel());
    }

    private int lastLevel() {
        return levelPoints().size() - 1;
    }
}

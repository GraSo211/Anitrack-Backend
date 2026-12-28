package com.graso.anitrack.game.engine;

import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.catalog.CatalogOption;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.model.GameRules;
import com.graso.anitrack.game.model.GameType;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class SceneEngine extends LevelRoundEngine {

    private static final int GENRES_LEVEL = 2;

    public record Payload(int animeId, List<UUID> frames) {
    }

    public record View(int level, int pointsAvailable, List<CatalogOption> guesses, List<UUID> frames,
                       Integer year, List<String> genres, String titleMask) {
    }

    public record Solution(CatalogOption anime) {
    }

    public SceneEngine(CatalogService catalog) {
        super(catalog);
    }

    @Override
    public GameType type() {
        return GameType.SCENE;
    }

    @Override
    protected List<Integer> levelPoints() {
        return GameRules.LEVEL_POINTS;
    }

    @Override
    protected int animeId(String payload) {
        return parse(payload).animeId();
    }

    @Override
    public Object view(String payload, RoundState state) {
        return new View(state.level(), pointsAvailable(state), guesses(state),
                parse(payload).frames().stream().limit(state.level() + 1L).toList(),
                year(payload, state),
                state.level() >= GENRES_LEVEL ? anime(payload).getGenres() : List.of(),
                titleMask(payload, state));
    }

    @Override
    public Object solution(String payload, RoundState state) {
        return new Solution(CatalogOption.from(anime(payload)));
    }

    private static Payload parse(String payload) {
        return GameJson.read(payload, Payload.class);
    }
}

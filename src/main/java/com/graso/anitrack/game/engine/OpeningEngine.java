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
public class OpeningEngine extends LevelRoundEngine {

    /** @param clips un recorte por nivel, cada vez más largo */
    public record Payload(int animeId, String song, String artist, List<UUID> clips) {
    }

    public record View(int level, int pointsAvailable, List<CatalogOption> guesses, UUID clip, int seconds,
                       Integer year, String artist, String titleMask) {
    }

    public record Solution(CatalogOption anime, String song, String artist, UUID clip) {
    }

    public OpeningEngine(CatalogService catalog) {
        super(catalog);
    }

    @Override
    public GameType type() {
        return GameType.OPENING;
    }

    @Override
    protected int animeId(String payload) {
        return parse(payload).animeId();
    }

    @Override
    public Object view(String payload, RoundState state) {
        Payload opening = parse(payload);
        return new View(state.level(), pointsAvailable(state), guesses(state),
                opening.clips().get(state.level()), GameRules.CLIP_SECONDS.get(state.level()),
                year(payload, state), isLastLevel(state) ? opening.artist() : null, titleMask(payload, state));
    }

    @Override
    public Object solution(String payload, RoundState state) {
        Payload opening = parse(payload);
        return new Solution(CatalogOption.from(anime(payload)), opening.song(), opening.artist(),
                opening.clips().get(opening.clips().size() - 1));
    }

    private static Payload parse(String payload) {
        return GameJson.read(payload, Payload.class);
    }
}

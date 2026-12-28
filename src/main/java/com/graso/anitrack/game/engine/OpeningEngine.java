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

    private static final int BLURRED_LEVEL = 1;

    /**
     * @param clips la canción; en las rondas viejas, varios recortes cada vez más largos
     * @param blurredVideo {@code null} en las rondas viejas, igual que {@code video}: se juegan solo con audio
     */
    public record Payload(int animeId, String song, String artist, List<UUID> clips, UUID blurredVideo, UUID video) {

        public UUID audio() {
            return clips.get(clips.size() - 1);
        }
    }

    /** @param video desde la segunda pista; {@code blurred} dice si es la versión difuminada */
    public record View(int level, int pointsAvailable, List<CatalogOption> guesses, UUID clip, UUID video, boolean blurred,
                       Integer year, String artist, String titleMask) {
    }

    public record Solution(CatalogOption anime, String song, String artist, UUID clip, UUID video) {
    }

    public OpeningEngine(CatalogService catalog) {
        super(catalog);
    }

    @Override
    public GameType type() {
        return GameType.OPENING;
    }

    @Override
    protected List<Integer> levelPoints() {
        return GameRules.OPENING_POINTS;
    }

    @Override
    protected int animeId(String payload) {
        return parse(payload).animeId();
    }

    @Override
    public Object view(String payload, RoundState state) {
        Payload opening = parse(payload);
        boolean blurred = level(state) == BLURRED_LEVEL;
        UUID video = blurred ? opening.blurredVideo() : isLastLevel(state) ? opening.video() : null;
        return new View(level(state), pointsAvailable(state), guesses(state), opening.audio(), video, blurred,
                year(payload, state), isLastLevel(state) ? opening.artist() : null, titleMask(payload, state));
    }

    @Override
    public Object solution(String payload, RoundState state) {
        Payload opening = parse(payload);
        return new Solution(CatalogOption.from(anime(payload)), opening.song(), opening.artist(),
                opening.audio(), opening.video());
    }

    private static Payload parse(String payload) {
        return GameJson.read(payload, Payload.class);
    }
}

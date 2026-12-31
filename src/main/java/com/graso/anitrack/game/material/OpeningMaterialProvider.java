package com.graso.anitrack.game.material;

import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.engine.OpeningEngine;
import com.graso.anitrack.game.media.MediaKind;
import com.graso.anitrack.game.media.MediaService;
import com.graso.anitrack.game.model.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
public class OpeningMaterialProvider implements MaterialProvider {

    private final AnimeThemesClient animeThemes;
    private final MediaService mediaService;
    /** Sin videos, las rondas se juegan solo con la canción. */
    private final boolean videos;

    public OpeningMaterialProvider(AnimeThemesClient animeThemes, MediaService mediaService,
                                   @Value("${anitrack.games.videos:false}") boolean videos) {
        this.animeThemes = animeThemes;
        this.mediaService = mediaService;
        this.videos = videos;
    }

    @Override
    public GameType type() {
        return GameType.OPENING;
    }

    /** Se busca por el id exacto del anime: no hay riesgo de que sea otra canción. */
    @Override
    public MaterialStatus initialStatus() {
        return MaterialStatus.APPROVED;
    }

    @Override
    public Optional<String> findPayload(CatalogAnime anime) {
        return animeThemes.findFirstOpening(anime.getAnilistId(), MediaService.MAX_BYTES)
                .filter(opening -> !videos || opening.videoUrl() != null)
                .map(opening -> GameJson.write(new OpeningEngine.Payload(anime.getAnilistId(), opening.song(), opening.artist(),
                        List.of(mediaService.registerClip(opening.audioUrl(), GameRules.SONG_SECONDS)),
                        videos ? mediaService.register(opening.videoUrl(), MediaKind.BLURRED_VIDEO) : null,
                        videos ? mediaService.register(opening.videoUrl(), MediaKind.VIDEO) : null)));
    }

    /** El de antes tenía recortes en vez de la canción entera, y ningún video. */
    @Override
    public boolean isOutdated(String payload) {
        OpeningEngine.Payload opening = parse(payload);
        return opening.clips().size() > 1 || videos && opening.video() == null;
    }

    @Override
    public boolean safeForAutomatic(String payload) {
        return true;
    }

    @Override
    public boolean isUsable(String payload) {
        OpeningEngine.Payload opening = parse(payload);
        return mediaService.isReachable(opening.audio())
                && (!videos || opening.video() != null && mediaService.isPublished(opening.video()));
    }

    @Override
    public Preview preview(String payload) {
        OpeningEngine.Payload opening = parse(payload);
        String label = opening.artist() == null ? opening.song() : opening.song() + " · " + opening.artist();
        return new Preview(label, List.of(), opening.audio());
    }

    @Override
    public List<RoundPlan> plan() {
        return GameRules.OPENING_ROUNDS.stream().map(d -> new RoundPlan(d, 1)).toList();
    }

    @Override
    public String roundPayload(List<GameMaterial> materials) {
        return materials.get(0).getPayload();
    }

    private static OpeningEngine.Payload parse(String payload) {
        return GameJson.read(payload, OpeningEngine.Payload.class);
    }
}

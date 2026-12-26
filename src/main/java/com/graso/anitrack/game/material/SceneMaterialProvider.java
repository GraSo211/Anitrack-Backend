package com.graso.anitrack.game.material;

import com.graso.anitrack.anime.client.anilist.AniListClient;
import com.graso.anitrack.anime.model.EpisodeThumbnail;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.catalog.GameSeed;
import com.graso.anitrack.game.engine.SceneEngine;
import com.graso.anitrack.game.media.MediaKind;
import com.graso.anitrack.game.media.MediaService;
import com.graso.anitrack.game.model.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/** Capturas de los episodios que AniList enlaza a las plataformas de streaming. */
@Component
@RequiredArgsConstructor
public class SceneMaterialProvider implements MaterialProvider {

    private static final int FRAMES = GameRules.LEVEL_POINTS.size();
    private static final Pattern EPISODE = Pattern.compile("Episode (\\d+)");

    private final AniListClient aniListClient;
    private final GameSeed seed;
    private final MediaService mediaService;

    @Override
    public GameType type() {
        return GameType.SCENE;
    }

    @Override
    public MaterialStatus initialStatus() {
        return MaterialStatus.PENDING;
    }

    @Override
    public Optional<String> findPayload(CatalogAnime anime) {
        List<String> images = seed.episodes(anime.getAnilistId())
                .orElseGet(() -> aniListClient.findEpisodeThumbnails(anime.getAnilistId())).stream()
                .filter(e -> e.url() != null && !e.url().isBlank())
                .sorted(Comparator.comparingInt(SceneMaterialProvider::number))
                .map(e -> e.url().replaceFirst("^http://", "https://"))
                .distinct().toList();
        if (images.size() <= FRAMES) {
            return Optional.empty();
        }
        // sin el primer episodio: su captura suele ser la imagen promocional
        List<String> rest = images.subList(1, images.size());
        List<UUID> frames = IntStream.range(0, FRAMES)
                .mapToObj(i -> rest.get(i * (rest.size() - 1) / (FRAMES - 1)))
                .map(url -> mediaService.register(url, MediaKind.IMAGE)).toList();
        return Optional.of(GameJson.write(new SceneEngine.Payload(anime.getAnilistId(), frames)));
    }

    /** Cuatro archivos distintos: algunas plataformas repiten la misma imagen en todos los episodios. */
    @Override
    public boolean safeForAutomatic(String payload) {
        List<String> prints = frames(payload).stream().map(mediaService::fingerprint).flatMap(Optional::stream).toList();
        return prints.size() == FRAMES && new HashSet<>(prints).size() == FRAMES;
    }

    @Override
    public boolean isUsable(String payload) {
        return frames(payload).stream().allMatch(mediaService::isReachable);
    }

    @Override
    public Preview preview(String payload) {
        return new Preview(null, frames(payload), null);
    }

    @Override
    public List<RoundPlan> plan() {
        return GameRules.LEVEL_ROUNDS.stream().map(d -> new RoundPlan(d, 1)).toList();
    }

    @Override
    public String roundPayload(List<GameMaterial> materials) {
        return materials.get(0).getPayload();
    }

    private static List<UUID> frames(String payload) {
        return GameJson.read(payload, SceneEngine.Payload.class).frames();
    }

    private static int number(EpisodeThumbnail episode) {
        Matcher matcher = EPISODE.matcher(episode.title() == null ? "" : episode.title());
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : Integer.MAX_VALUE;
    }
}

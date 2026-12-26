package com.graso.anitrack.game.material;

import com.graso.anitrack.anime.client.anilist.AniListClient;
import com.graso.anitrack.anime.model.EpisodeThumbnail;
import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.engine.SceneEngine;
import com.graso.anitrack.game.media.MediaKind;
import com.graso.anitrack.game.media.MediaService;
import com.graso.anitrack.game.model.MaterialStatus;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.*;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class SceneMaterialProviderTest {

    private final AniListClient aniList = mock(AniListClient.class);
    private final MediaService media = mock(MediaService.class);
    private final SceneMaterialProvider provider = new SceneMaterialProvider(aniList, new com.graso.anitrack.game.catalog.GameSeed(false), media);

    private static EpisodeThumbnail episode(int number) {
        return new EpisodeThumbnail("Episode " + number + " - T", "https://img1.ak.crunchyroll.com/" + number + ".jpg");
    }

    private Optional<String> find(List<EpisodeThumbnail> episodes) {
        when(aniList.findEpisodeThumbnails(1)).thenReturn(episodes);
        when(media.register(any(), any())).thenAnswer(i -> UUID.randomUUID());
        return provider.findPayload(GameFixtures.anime(1, 1).build());
    }

    @Test
    void takesFourSpreadEpisodesAndSkipsTheFirst() {
        // AniList a veces las devuelve de la última a la primera
        List<EpisodeThumbnail> episodes = new ArrayList<>(IntStream.rangeClosed(1, 13).mapToObj(SceneMaterialProviderTest::episode).toList());
        Collections.reverse(episodes);

        SceneEngine.Payload payload = GameJson.read(find(episodes).orElseThrow(), SceneEngine.Payload.class);

        ArgumentCaptor<String> urls = ArgumentCaptor.forClass(String.class);
        verify(media, times(4)).register(urls.capture(), eq(MediaKind.IMAGE));
        assertThat(urls.getAllValues()).doesNotHaveDuplicates().noneMatch(u -> u.endsWith("/1.jpg"));
        List<Integer> numbers = urls.getAllValues().stream().map(u -> Integer.valueOf(u.replaceAll(".*/(\\d+)\\.jpg", "$1"))).toList();
        assertThat(Collections.max(numbers) - Collections.min(numbers)).isGreaterThanOrEqualTo(8);
        assertThat(payload.frames()).hasSize(4);
        assertThat(provider.initialStatus()).isEqualTo(MaterialStatus.PENDING);
    }

    @Test
    void needsFiveDifferentImages() {
        assertThat(find(List.of(episode(1), episode(2), episode(3), episode(4)))).isEmpty();
        assertThat(find(List.of(episode(1), episode(2), episode(2), episode(3), episode(4)))).isEmpty();
        assertThat(find(List.of())).isEmpty();
        verify(media, never()).register(any(), any());
    }

    @Test
    void automaticUseNeedsFourDistinctFiles() {
        List<UUID> frames = IntStream.range(0, 4).mapToObj(i -> UUID.randomUUID()).toList();
        String payload = GameJson.write(new SceneEngine.Payload(1, frames));
        for (int i = 0; i < 4; i++) when(media.fingerprint(frames.get(i))).thenReturn(Optional.of("h" + i));
        assertThat(provider.safeForAutomatic(payload)).isTrue();
        when(media.fingerprint(frames.get(3))).thenReturn(Optional.of("h0"));
        assertThat(provider.safeForAutomatic(payload)).isFalse();
        when(media.fingerprint(frames.get(3))).thenReturn(Optional.empty());
        assertThat(provider.safeForAutomatic(payload)).isFalse();
    }
}

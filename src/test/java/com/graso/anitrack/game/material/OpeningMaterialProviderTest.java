package com.graso.anitrack.game.material;

import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.engine.OpeningEngine;
import com.graso.anitrack.game.media.MediaKind;
import com.graso.anitrack.game.media.MediaService;
import com.graso.anitrack.game.model.GameRules;
import com.graso.anitrack.game.model.MaterialStatus;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class OpeningMaterialProviderTest {

    private final MediaService media = mock(MediaService.class);
    private boolean videos = true;

    private static String theme(String type, int sequence, String group, String song, String entries) {
        return """
                {"type":"%s","sequence":%d,"group":%s,"song":{"title":{"romaji":%s},"performances":[
                  {"alias":null,"artist":{"name":{"main":"Linked Horizon"}}},{"alias":"Alias","artist":{"name":{"main":"Otro"}}}]},
                 "animethemeentries":[%s]}""".formatted(type, sequence, group, song, entries);
    }

    private static String entry(boolean spoiler, String overlap, String file, int size) {
        return """
                {"spoiler":%s,"nsfw":false,"videos":{"nodes":[{"overlap":"%s","link":"https://v.animethemes.moe/%s.webm","size":40000000,"resolution":720,"nc":true,"subbed":false,"lyrics":false,"audio":{"link":"https://a.animethemes.moe/%s.ogg","size":%d}}]}}"""
                .formatted(spoiler, overlap, file, file, size);
    }

    private Optional<String> find(HttpStatus status, String body) {
        WebClient client = WebClient.builder().exchangeFunction(r -> Mono.just(ClientResponse.create(status)
                .header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body(body).build())).build();
        when(media.registerClip(any(), anyInt())).thenAnswer(i -> UUID.randomUUID());
        when(media.register(any(), any())).thenAnswer(i -> UUID.randomUUID());
        return new OpeningMaterialProvider(new AnimeThemesClient(client), media, videos).findPayload(GameFixtures.anime(16498, 1).build());
    }

    private Optional<String> themes(String... themes) {
        return find(HttpStatus.OK, "{\"data\":{\"findAnimeByExternalSite\":[{\"animethemes\":[" + String.join(",", themes) + "]}]}}");
    }

    @Test
    void takesTheFirstCleanOpening() {
        String good = entry(false, "NONE", "OP1", 3_000_000);
        OpeningEngine.Payload payload = GameJson.read(themes(
                theme("ED", 1, null, "\"Ending\"", good), theme("OP", 2, null, "\"Segundo\"", good),
                theme("OP", 1, "{\"name\":\"English Version\"}", "\"Inglés\"", good),
                theme("OP", 1, null, "\"Guren no Yumiya\"", entry(false, "OVER", "tapado", 1) + "," + good)
        ).orElseThrow(), OpeningEngine.Payload.class);

        assertThat(payload).returns("Guren no Yumiya", OpeningEngine.Payload::song)
                .returns("Linked Horizon, Alias", OpeningEngine.Payload::artist).returns(16498, OpeningEngine.Payload::animeId);
        assertThat(payload.clips()).hasSize(1);
        assertThat(payload.blurredVideo()).isNotNull().isNotEqualTo(payload.video());
        verify(media).registerClip("https://a.animethemes.moe/OP1.ogg", GameRules.SONG_SECONDS);
        verify(media).register("https://v.animethemes.moe/OP1.webm", MediaKind.BLURRED_VIDEO);
        verify(media).register("https://v.animethemes.moe/OP1.webm", MediaKind.VIDEO);
    }

    private static String video(String file, long size, int resolution, boolean nc, boolean lyrics) {
        return """
                {"overlap":"NONE","link":"https://v.animethemes.moe/%s.webm","size":%d,"resolution":%d,"nc":%s,"subbed":false,"lyrics":%s,
                 "audio":{"link":"https://a.animethemes.moe/%s.ogg","size":1}}""".formatted(file, size, resolution, nc, lyrics, file);
    }

    private Optional<String> videos(String... videos) {
        return themes(theme("OP", 1, null, "\"A\"", "{\"spoiler\":false,\"nsfw\":false,\"videos\":{\"nodes\":[" + String.join(",", videos) + "]}}"));
    }

    @Test
    void prefersTheLightestVideoWithoutCreditsOrLyrics() {
        assertThat(videos(video("creditos", 10, 720, false, false), video("letra", 10, 720, true, true), video("chico", 10, 360, true, false),
                video("pesado", 90_000_000, 1080, true, false), video("bueno", 40_000_000, 720, true, false))).isPresent();
        verify(media).register("https://v.animethemes.moe/bueno.webm", MediaKind.VIDEO);
    }

    @Test
    void anOpeningWithoutAUsableVideoIsNoMaterial() {
        assertThat(videos(video("enorme", 500_000_000, 1080, true, false))).isEmpty();
        verify(media, never()).registerClip(any(), anyInt());
    }

    @Test
    void materialFromBeforeTheVideoIsNotUsed() {
        OpeningMaterialProvider provider = new OpeningMaterialProvider(null, media, true);
        UUID audio = UUID.randomUUID();
        UUID video = UUID.randomUUID();
        String old = "{\"animeId\":1,\"song\":\"A\",\"artist\":null,\"clips\":[\"" + audio + "\"]}";
        String current = GameJson.write(new OpeningEngine.Payload(1, "A", null, List.of(audio), UUID.randomUUID(), video));
        when(media.isReachable(audio)).thenReturn(true);
        when(media.isPublished(video)).thenReturn(true);
        assertThat(provider.isOutdated(old)).isTrue();
        assertThat(provider.isUsable(old)).isFalse();
        assertThat(provider.isOutdated(current)).isFalse();
        assertThat(provider.isUsable(current)).isTrue();
    }

    @Test
    void withoutVideosTheSongIsEnoughAndOldMaterialStillWorks() {
        videos = false;
        OpeningEngine.Payload payload = GameJson.read(videos(video("enorme", 500_000_000, 1080, true, false)).orElseThrow(), OpeningEngine.Payload.class);
        assertThat(payload).returns(null, OpeningEngine.Payload::video).returns(null, OpeningEngine.Payload::blurredVideo);
        verify(media, never()).register(any(), any());

        OpeningMaterialProvider provider = new OpeningMaterialProvider(null, media, false);
        UUID audio = UUID.randomUUID();
        String old = "{\"animeId\":1,\"song\":\"A\",\"artist\":null,\"clips\":[\"" + UUID.randomUUID() + "\",\"" + audio + "\"]}";
        when(media.isReachable(audio)).thenReturn(true);
        assertThat(provider.isOutdated(old)).isTrue();
        assertThat(provider.isUsable(old)).isTrue();
        assertThat(provider.isOutdated(GameJson.write(payload))).isFalse();
        verify(media, never()).isPublished(any());
    }

    @Test
    void skipsSpoilersHugeFilesAndUntitledSongs() {
        assertThat(themes(theme("OP", 1, null, "\"A\"", entry(true, "NONE", "x", 1)),
                theme("OP", 2, null, "\"B\"", entry(false, "NONE", "x", 9_000_000)),
                theme("OP", 3, null, "null", entry(false, "NONE", "x", 1)))).isEmpty();
        assertThat(themes()).isEmpty();
        assertThat(find(HttpStatus.OK, "{\"data\":{\"findAnimeByExternalSite\":[]}}")).isEmpty();
        verify(media, never()).registerClip(any(), anyInt());
    }

    /** Un fallo no debe parecer "este anime no tiene openings". */
    @Test
    void failuresAreNotMissingMaterial() {
        assertThatThrownBy(() -> find(HttpStatus.SERVICE_UNAVAILABLE, "{}")).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> find(HttpStatus.OK, "{\"errors\":[{\"message\":\"x\"}]}")).isInstanceOf(RuntimeException.class);
    }

    @Test
    void isApprovedOnArrival() {
        assertThat(new OpeningMaterialProvider(null, media, true).initialStatus()).isEqualTo(MaterialStatus.APPROVED);
    }
}

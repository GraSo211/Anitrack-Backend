package com.graso.anitrack.game.material;

import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.engine.OpeningEngine;
import com.graso.anitrack.game.media.MediaService;
import com.graso.anitrack.game.model.MaterialStatus;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class OpeningMaterialProviderTest {

    private final MediaService media = mock(MediaService.class);

    private static String theme(String type, int sequence, String group, String song, String entries) {
        return """
                {"type":"%s","sequence":%d,"group":%s,"song":{"title":{"romaji":%s},"performances":[
                  {"alias":null,"artist":{"name":{"main":"Linked Horizon"}}},{"alias":"Alias","artist":{"name":{"main":"Otro"}}}]},
                 "animethemeentries":[%s]}""".formatted(type, sequence, group, song, entries);
    }

    private static String entry(boolean spoiler, String overlap, String file, int size) {
        return """
                {"spoiler":%s,"nsfw":false,"videos":{"nodes":[{"overlap":"%s","audio":{"link":"https://a.animethemes.moe/%s.ogg","size":%d}}]}}"""
                .formatted(spoiler, overlap, file, size);
    }

    private Optional<String> find(HttpStatus status, String body) {
        WebClient client = WebClient.builder().exchangeFunction(r -> Mono.just(ClientResponse.create(status)
                .header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body(body).build())).build();
        when(media.registerClip(any(), anyInt())).thenAnswer(i -> UUID.randomUUID());
        return new OpeningMaterialProvider(new AnimeThemesClient(client), media).findPayload(GameFixtures.anime(16498, 1).build());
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
        assertThat(payload.clips()).hasSize(4).doesNotHaveDuplicates();
        for (int seconds : new int[]{3, 8, 15, 30}) {
            verify(media).registerClip(eq("https://a.animethemes.moe/OP1.ogg"), eq(seconds));
        }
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
        assertThat(new OpeningMaterialProvider(null, media).initialStatus()).isEqualTo(MaterialStatus.APPROVED);
    }
}

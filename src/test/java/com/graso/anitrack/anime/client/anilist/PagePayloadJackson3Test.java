package com.graso.anitrack.anime.client.anilist;

import com.graso.anitrack.anime.client.anilist.dto.ResponseFetchByIdAniListDto;
import com.graso.anitrack.anime.client.anilist.mapper.AniListAnimeMapper;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** Decodes page-shaped payloads with Jackson 3, the mapper type WebClient uses at runtime. */
class PagePayloadJackson3Test {

    private final JsonMapper mapper = JsonMapper.builder().build();
    private final AniListAnimeMapper animeMapper = new AniListAnimeMapper();

    @Test
    void decodesCharacterPagePayload() {
        String json = "{\"data\":{\"Media\":{\"id\":154587,\"characters\":{\"pageInfo\":{\"total\":50,\"hasNextPage\":true},"
                + "\"edges\":[{\"role\":\"MAIN\",\"node\":{\"id\":1,\"name\":{\"full\":\"Frieren\"}},\"voiceActors\":[]}]}}}}";
        var dto = mapper.readValue(json, ResponseFetchByIdAniListDto.class);
        var page = animeMapper.toCharacterPage(dto.data().media().characters(), 2);
        assertThat(page.page()).isEqualTo(2);
        assertThat(page.items()).hasSize(1);
        assertThat(page.hasNextPage()).isTrue();
    }

    @Test
    void decodesStaffPagePayload() {
        String json = "{\"data\":{\"Media\":{\"id\":154587,\"staff\":{\"pageInfo\":{\"total\":50,\"hasNextPage\":false},"
                + "\"edges\":[{\"role\":\"Director\",\"node\":{\"id\":9,\"name\":{\"full\":\"X\"}}}]}}}}";
        var dto = mapper.readValue(json, ResponseFetchByIdAniListDto.class);
        var page = animeMapper.toStaffPage(dto.data().media().staff(), 3);
        assertThat(page.page()).isEqualTo(3);
        assertThat(page.items()).hasSize(1);
    }

    @Test
    void decodesBatchPayload() {
        String json = "{\"data\":{\"Page\":{\"media\":[{\"id\":1,\"idMal\":1}]}}}";
        var dto = mapper.readValue(json, com.graso.anitrack.anime.client.anilist.dto.ResponseBatchAniListDto.class);
        assertThat(dto.data().page().media()).hasSize(1);
    }
}

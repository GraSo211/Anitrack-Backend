package com.graso.anitrack.anime.client.anilist.mapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.graso.anitrack.anime.client.anilist.dto.ResponseFetchByIdAniListDto;
import com.graso.anitrack.anime.controller.dto.AnimeResponse;
import com.graso.anitrack.anime.model.*;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class AniListAnimeMapperDetailTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AniListAnimeMapper mapper = new AniListAnimeMapper();

    private Anime map(String fixture) throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/anilist/" + fixture)) {
            return mapper.toDomain(objectMapper.readValue(in, ResponseFetchByIdAniListDto.class));
        }
    }

    @Test
    void mapsRankingsTagsAndOnlyStreamingLinks() throws Exception {
        Anime a = map("media-detail.json");
        assertThat(a.getRankings()).extracting(MediaRanking::rank).containsExactly(1, 4);
        assertThat(a.getRankings().get(0).allTime()).isTrue();
        assertThat(a.getTags()).extracting(MediaTag::name, MediaTag::spoiler)
                .containsExactly(tuple("Elf", false), tuple("Tragedy", true));
        assertThat(a.getStreamingLinks()).extracting(StreamingLink::site).containsExactly("Crunchyroll");
    }

    @Test
    void mapsCharactersWithFirstJapaneseVoiceActorOrNull() throws Exception {
        PageResult<AnimeCharacter> c = map("media-detail.json").getCharacters();
        assertThat(c.items()).extracting(AnimeCharacter::name).containsExactly("Frieren", "Stark");
        assertThat(c.items().get(0).voiceActor().name()).isEqualTo("Atsumi Tanezaki");
        assertThat(c.items().get(1).voiceActor()).isNull();
        assertThat(c.items().get(1).image()).isEqualTo("https://i/s.png");
        assertThat(c.hasNextPage()).isTrue();
        assertThat(c.total()).isEqualTo(40);
        assertThat(c.page()).isEqualTo(1);
    }

    @Test
    void groupsStaffByPersonKeepingFirstAppearanceOrder() throws Exception {
        PageResult<StaffMember> s = map("media-detail.json").getStaff();
        assertThat(s.items()).extracting(StaffMember::name).containsExactly("Keiichirou Saitou", "Evan Call");
        assertThat(s.items().get(0).roles()).containsExactly("Director", "Storyboard (ep 1)");
    }

    @Test
    void staffPreviewShowsSixPeopleAndHasMoreWhenGroupedExceedsSix() throws Exception {
        String edges = IntStream.rangeClosed(1, 8)
                .mapToObj(i -> "{\"role\":\"R" + i + "\",\"node\":{\"id\":" + i
                        + ",\"name\":{\"full\":\"P" + i + "\"}}}")
                .collect(Collectors.joining(","));
        String json = "{\"data\":{\"Media\":{\"id\":1,\"description\":\"<p>x</p>\","
                + "\"staff\":{\"pageInfo\":{\"total\":8,\"hasNextPage\":false},\"edges\":[" + edges + "]}}}}";
        Anime a = mapper.toDomain(objectMapper.readValue(json, ResponseFetchByIdAniListDto.class));
        assertThat(a.getStaff().items()).hasSize(6);
        assertThat(a.getStaff().hasNextPage()).isTrue();
    }

    @Test
    void batchShapedMediaLeavesNewFieldsNull() throws Exception {
        Anime a = map("media-empty.json");
        assertThat(a.getRankings()).isNull();
        assertThat(a.getCharacters()).isNull();
        assertThat(AnimeResponse.from(a).staff()).isNull();
    }

    @Test
    void staffPageGroupsWithinPageAndKeepsPageNumber() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/anilist/media-detail.json")) {
            ResponseFetchByIdAniListDto dto = objectMapper.readValue(in, ResponseFetchByIdAniListDto.class);
            PageResult<StaffMember> p = mapper.toStaffPage(dto.data().media().staff(), 3);
            assertThat(p.page()).isEqualTo(3);
            assertThat(p.items()).hasSize(2);
            assertThat(p.hasNextPage()).isFalse();
        }
    }

    @Test
    void nullElementsInListsAreSkippedInsteadOfFailing() throws Exception {
        String json = "{\"data\":{\"Media\":{\"id\":1,\"description\":\"<p>x</p>\","
                + "\"rankings\":[null,{\"rank\":null,\"type\":\"RATED\"},{\"rank\":2,\"type\":\"RATED\"}],"
                + "\"tags\":[null,{\"name\":\"Elf\",\"rank\":90}],"
                + "\"externalLinks\":[null,{\"type\":\"STREAMING\",\"site\":\"Crunchyroll\",\"url\":\"u\"}],"
                + "\"characters\":{\"edges\":[null,{\"role\":\"MAIN\",\"node\":null},"
                + "{\"role\":\"MAIN\",\"node\":{\"id\":1,\"name\":{\"full\":\"Frieren\"}}}]},"
                + "\"staff\":{\"edges\":[null,{\"role\":\"Director\",\"node\":null},"
                + "{\"role\":\"Director\",\"node\":{\"id\":2,\"name\":{\"full\":\"Saito\"}}}]}}}}";
        Anime a = mapper.toDomain(objectMapper.readValue(json, ResponseFetchByIdAniListDto.class));
        assertThat(a.getRankings()).extracting(MediaRanking::rank).containsExactly(2);
        assertThat(a.getTags()).extracting(MediaTag::name).containsExactly("Elf");
        assertThat(a.getStreamingLinks()).extracting(StreamingLink::site).containsExactly("Crunchyroll");
        assertThat(a.getCharacters().items()).extracting(AnimeCharacter::name).containsExactly("Frieren");
        assertThat(a.getStaff().items()).extracting(StaffMember::name).containsExactly("Saito");
    }

    @Test
    void personImagePrefersMediumAndFallsBackToLarge() throws Exception {
        String json = "{\"data\":{\"Media\":{\"id\":1,\"description\":\"<p>x</p>\","
                + "\"characters\":{\"edges\":["
                + "{\"node\":{\"id\":1,\"image\":{\"large\":\"L\",\"medium\":\"M\"}}},"
                + "{\"node\":{\"id\":2,\"image\":{\"large\":\"L2\"}}}]}}}}";
        Anime a = mapper.toDomain(objectMapper.readValue(json, ResponseFetchByIdAniListDto.class));
        assertThat(a.getCharacters().items()).extracting(AnimeCharacter::image).containsExactly("M", "L2");
    }
}

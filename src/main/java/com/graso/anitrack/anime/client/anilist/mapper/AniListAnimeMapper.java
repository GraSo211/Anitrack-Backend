package com.graso.anitrack.anime.client.anilist.mapper;

import com.graso.anitrack.anime.client.anilist.dto.*;
import com.graso.anitrack.anime.model.*;
import com.graso.anitrack.recommendation.model.RecommendedAnime;
import com.graso.anitrack.recommendation.model.SeedMedia;
import com.graso.anitrack.recommendation.service.RecommendationRanker;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Component
public class AniListAnimeMapper {

    private static final int STAFF_PREVIEW_SIZE = 6;

    public Anime toDomain(ResponseFetchByIdAniListDto response) {
        return toDomain(response.data().media());
    }

    public Anime toDomain(ResponseFetchByIdAniListDto.Data.Media dto) {
        String cleanDescription = Jsoup.clean(
                dto.description(),
                Safelist.basic()
        );

        return new Anime(
                dto.id(),
                dto.idMal() != null ? dto.idMal().intValue() : null,

                mapTitle(dto.title()),
                mapStatus(dto.status()),
                cleanDescription,
                mapFuzzyDate(dto.startDate()),
                mapFuzzyDate(dto.endDate()),

                mapSeason(dto.season()),
                dto.seasonYear(),

                dto.episodes(),
                dto.duration(),

                null, // countryOfOrigin

                mapSource(dto.source()),

                mapTrailer(dto.trailer()),
                mapCoverImage(dto.coverImage()),
                dto.bannerImage(),

                safeList(dto.genres()),
                safeList(dto.synonyms()),

                dto.averageScore(),
                dto.popularity(),

                mapRelations(dto.relations()),

                extractMainStudio(dto.studios()),

                dto.isAdult() != null ? dto.isAdult() : false,

                mapAiringSchedule(dto.nextAiringEpisode()),

                mapRankings(dto.rankings()),
                mapTags(dto.tags()),
                mapStreamingLinks(dto.externalLinks()),
                dto.characters() != null ? toCharacterPage(dto.characters(), 1) : null,
                mapStaffPreview(dto.staff())
        );
    }

    public PageResult<AnimeCharacter> toCharacterPage(ResponseFetchByIdAniListDto.Data.Characters dto, int page) {
        List<ResponseFetchByIdAniListDto.Data.CharacterEdge> edges =
                dto != null && dto.edges() != null ? dto.edges() : List.of();
        List<AnimeCharacter> items = edges.stream()
                .filter(Objects::nonNull)
                .filter(edge -> edge.node() != null)
                .map(edge -> {
                    ResponseFetchByIdAniListDto.Data.Person node = edge.node();
                    return new AnimeCharacter(
                            node.id(),
                            fullName(node),
                            nativeName(node),
                            personImage(node),
                            edge.role(),
                            firstVoiceActor(edge.voiceActors())
                    );
                })
                .toList();
        return new PageResult<>(items, page, hasNext(dto != null ? dto.pageInfo() : null), total(dto != null ? dto.pageInfo() : null));
    }

    public PageResult<StaffMember> toStaffPage(ResponseFetchByIdAniListDto.Data.Staff dto, int page) {
        return toStaffPage(dto, page, Integer.MAX_VALUE);
    }

    private PageResult<StaffMember> mapStaffPreview(ResponseFetchByIdAniListDto.Data.Staff dto) {
        return dto != null ? toStaffPage(dto, 1, STAFF_PREVIEW_SIZE) : null;
    }

    private PageResult<StaffMember> toStaffPage(ResponseFetchByIdAniListDto.Data.Staff dto, int page, int limit) {
        List<ResponseFetchByIdAniListDto.Data.StaffEdge> edges =
                dto != null && dto.edges() != null ? dto.edges() : List.of();
        Map<Integer, ResponseFetchByIdAniListDto.Data.Person> people = new LinkedHashMap<>();
        Map<Integer, List<String>> roles = new LinkedHashMap<>();
        for (ResponseFetchByIdAniListDto.Data.StaffEdge edge : edges) {
            if (edge == null || edge.node() == null) continue;
            people.putIfAbsent(edge.node().id(), edge.node());
            List<String> personRoles = roles.computeIfAbsent(edge.node().id(), k -> new ArrayList<>());
            if (edge.role() != null) personRoles.add(edge.role());
        }
        List<StaffMember> grouped = people.values().stream()
                .map(p -> new StaffMember(p.id(), fullName(p), nativeName(p), personImage(p), List.copyOf(roles.get(p.id()))))
                .toList();
        boolean truncated = grouped.size() > limit;
        List<StaffMember> items = truncated ? grouped.subList(0, limit) : grouped;
        ResponseFetchByIdAniListDto.Data.PageInfo info = dto != null ? dto.pageInfo() : null;
        return new PageResult<>(items, page, truncated || hasNext(info), total(info));
    }

    public AnimeTopSeason toAnimeTopSeason(ResponseTopSeasonAnimeDto.Data.AnimeData.Media response) {
        return new AnimeTopSeason(
                response.id(),
                mapTitle(response.title()),
                response.bannerImage(),
                response.meanScore(),
                response.popularity()
        );
    }

    public AnimeReleasing toAnimeReleasing(ResponseReleasingAnimesAniListDto.Data.Page.Schedule schedule) {
        var media = schedule.media();
        return new AnimeReleasing(
                media.id(),
                media.idMal(),
                media.title(),
                media.coverImage(),
                new AiringSchedule(schedule.id(), schedule.airingAt(), schedule.timeUntilAiring(), schedule.episode(), schedule.mediaId())
        );
    }

    public AnimeCard toAnimeCard(ResponseAnimeCardAniListDto.Data.Page.Media response) {
        return new AnimeCard(
                response.id(),
                response.idMal(),
                response.title(),
                response.coverImage(),
                response.format(),
                response.averageScore(),
                response.genres(),
                response.description() != null ? Jsoup.clean(response.description(), Safelist.basic()) : null,
                response.bannerImage()
        );
    }

    public SeedMedia toSeedMedia(ResponseRecommendationsAniListDto.Data.Media response) {
        return new SeedMedia(response.idMal(), safeList(response.genres()),
                toRecommendedAnimes(response.recommendations()));
    }

    /** Descarta recomendaciones sin destino, que no sean anime, para adultos o sin votos positivos. */
    public List<RecommendedAnime> toRecommendedAnimes(ResponseRecommendationsAniListDto.Data.Recommendations response) {
        List<ResponseRecommendationsAniListDto.Data.Node> nodes =
                response != null ? safeList(response.nodes()) : List.of();
        return nodes.stream()
                .filter(Objects::nonNull)
                .filter(node -> node.rating() != null && node.rating() > 0)
                .filter(node -> isSafeAnime(node.mediaRecommendation()))
                .map(node -> new RecommendedAnime(node.rating(), toAnimeCard(node.mediaRecommendation()),
                        relevantPrequelMalIds(node.mediaRecommendation())))
                .toList();
    }

    /** Solo se guardan los ids de las precuelas que cuentan; las relaciones no llegan a la caché. */
    private List<Integer> relevantPrequelMalIds(ResponseRecommendationsAniListDto.Data.Recommended media) {
        if (media.relations() == null) return List.of();
        return safeList(media.relations().edges()).stream()
                .filter(edge -> edge != null && edge.node() != null)
                .filter(edge -> RecommendationRanker.isRelevantPrequel(edge.relationType(), edge.node().type(),
                        edge.node().format(), edge.node().startDate(), media.startDate()))
                .map(edge -> edge.node().idMal())
                .toList();
    }

    private boolean isSafeAnime(ResponseRecommendationsAniListDto.Data.Recommended media) {
        return media != null && "ANIME".equals(media.type()) && !Boolean.TRUE.equals(media.isAdult());
    }

    private AnimeCard toAnimeCard(ResponseRecommendationsAniListDto.Data.Recommended media) {
        return new AnimeCard(
                media.id(),
                media.idMal(),
                media.title(),
                media.coverImage(),
                media.format(),
                media.averageScore(),
                safeList(media.genres()),
                null,
                null
        );
    }

    public Tag toTag(ResponseTagsAniListDto.Data.MediaTagCollection response) {
        return new Tag(
                response.name(),
                response.description(),
                response.isAdult()
        );
    }

    public Genre toGenre(String response) {
        return new Genre(response);
    }

    private MediaTitle mapTitle(ResponseTopSeasonAnimeDto.Data.AnimeData.Media.Title title) {
        if (title == null) return null;
        return new MediaTitle(title.romaji(), title.english());
    }

    private MediaTitle mapTitle(ResponseFetchByIdAniListDto.Data.Title title) {
        if (title == null) return null;
        return new MediaTitle(title.romaji(), title.english());
    }

    private MediaStatus mapStatus(String status) {
        return status != null ? MediaStatus.valueOf(status) : null;
    }

    private MediaSeason mapSeason(String season) {
        return season != null ? MediaSeason.valueOf(season) : null;
    }

    private MediaSource mapSource(String source) {
        return source != null ? MediaSource.valueOf(source) : null;
    }

    private FuzzyDate mapFuzzyDate(ResponseFetchByIdAniListDto.Data.StartDate date) {
        if (date == null) return null;
        if (date.year() == null || date.month() == null || date.day() == null) {
            return null;
        }
        return new FuzzyDate(date.year(), date.month(), date.day());
    }

    private FuzzyDate mapFuzzyDate(ResponseFetchByIdAniListDto.Data.EndDate date) {
        if (date == null) return null;
        if (date.year() == null || date.month() == null || date.day() == null) {
            return null;
        }
        return new FuzzyDate(date.year(), date.month(), date.day());
    }

    private MediaTrailer mapTrailer(ResponseFetchByIdAniListDto.Data.Trailer trailer) {
        if (trailer == null) return null;
        return new MediaTrailer(
                trailer.id(),
                trailer.site(),
                trailer.thumbnail()
        );
    }

    private MediaCoverImage mapCoverImage(ResponseFetchByIdAniListDto.Data.CoverImage cover) {
        if (cover == null) return null;
        return new MediaCoverImage(
                cover.extraLarge(),
                cover.large(),
                cover.medium(),
                cover.color()
        );
    }

    private AiringSchedule mapAiringSchedule(ResponseFetchByIdAniListDto.Data.NextAiringEpisode airing) {
        if (airing == null) return null;
        return new AiringSchedule(
                airing.id(),
                airing.airingAt(),
                airing.timeUntilAiring(),
                airing.episode(),
                airing.mediaId()
        );
    }

    private MediaRelations mapRelations(ResponseFetchByIdAniListDto.Data.Relations relations) {
        if (relations == null || relations.edges() == null) {
            return MediaRelations.empty();
        }

        return new MediaRelations(
                relations.edges().stream()
                        .map(edge -> new MediaRelation(
                                edge.node().id(),
                                TypeMediaRelation.valueOf(edge.relationType()),
                                edge.node().type(),
                                edge.node().title().romaji(),
                                edge.node().coverImage().extraLarge()
                        ))
                        .toList()
        );
    }

    private String extractMainStudio(ResponseFetchByIdAniListDto.Data.Studios studios) {
        if (studios == null || studios.edges() == null) return null;

        return studios.edges().stream()
                .filter(ResponseFetchByIdAniListDto.Data.StudioEdge::isMain)
                .map(edge -> edge.node().name())
                .findFirst()
                .orElse(null);
    }

    private <T> List<T> safeList(List<T> list) {
        return list != null ? list : List.of();
    }

    private List<MediaRanking> mapRankings(List<ResponseFetchByIdAniListDto.Data.Ranking> rankings) {
        if (rankings == null) return null;
        return rankings.stream()
                .filter(Objects::nonNull)
                .filter(r -> r.rank() != null)
                .map(r -> new MediaRanking(
                        r.rank(),
                        r.type(),
                        r.format(),
                        r.year(),
                        r.season(),
                        Boolean.TRUE.equals(r.allTime())
                ))
                .toList();
    }

    private List<MediaTag> mapTags(List<ResponseFetchByIdAniListDto.Data.MediaTagDto> tags) {
        if (tags == null) return null;
        return tags.stream()
                .filter(Objects::nonNull)
                .map(t -> new MediaTag(
                        t.name(),
                        t.rank() != null ? t.rank() : 0,
                        t.category(),
                        Boolean.TRUE.equals(t.isGeneralSpoiler()) || Boolean.TRUE.equals(t.isMediaSpoiler())
                ))
                .toList();
    }

    private List<StreamingLink> mapStreamingLinks(List<ResponseFetchByIdAniListDto.Data.ExternalLink> links) {
        if (links == null) return null;
        return links.stream()
                .filter(Objects::nonNull)
                .filter(l -> "STREAMING".equals(l.type()))
                .map(l -> new StreamingLink(l.site(), l.url(), l.icon(), l.color(), l.language()))
                .toList();
    }

    private VoiceActor firstVoiceActor(List<ResponseFetchByIdAniListDto.Data.Person> actors) {
        if (actors == null || actors.isEmpty() || actors.get(0) == null) return null;
        ResponseFetchByIdAniListDto.Data.Person a = actors.get(0);
        return new VoiceActor(a.id(), fullName(a), nativeName(a), personImage(a));
    }

    private String fullName(ResponseFetchByIdAniListDto.Data.Person p) {
        return p.name() != null ? p.name().full() : null;
    }

    private String nativeName(ResponseFetchByIdAniListDto.Data.Person p) {
        return p.name() != null ? p.name().nativeName() : null;
    }

    private String personImage(ResponseFetchByIdAniListDto.Data.Person p) {
        if (p.image() == null) return null;
        return p.image().medium() != null ? p.image().medium() : p.image().large();
    }

    private boolean hasNext(ResponseFetchByIdAniListDto.Data.PageInfo info) {
        return info != null && Boolean.TRUE.equals(info.hasNextPage());
    }

    private Integer total(ResponseFetchByIdAniListDto.Data.PageInfo info) {
        return info != null ? info.total() : null;
    }

    private static final int CATALOG_TAGS = 5;

    public CatalogEntry toCatalogEntry(ResponseCatalogAniListDto.Media media) {
        List<ResponseCatalogAniListDto.Edge> chain = media.relations() == null || media.relations().edges() == null
                ? List.of()
                : media.relations().edges().stream()
                .filter(e -> e.node() != null && "ANIME".equals(e.node().type()))
                .filter(e -> "PREQUEL".equals(e.relationType()) || "SEQUEL".equals(e.relationType()))
                .toList();
        List<String> tags = media.tags() == null ? List.of() : media.tags().stream()
                .filter(t -> !t.isMediaSpoiler() && !t.isGeneralSpoiler())
                .sorted(java.util.Comparator.comparing((ResponseCatalogAniListDto.Tag t) -> t.rank() == null ? 0 : t.rank()).reversed())
                .limit(CATALOG_TAGS)
                .map(ResponseCatalogAniListDto.Tag::name)
                .toList();
        Integer year = media.seasonYear() != null ? media.seasonYear()
                : media.startDate() == null ? null : media.startDate().year();
        String studio = media.studios() == null || media.studios().nodes() == null || media.studios().nodes().isEmpty()
                ? null : media.studios().nodes().get(0).name();
        return new CatalogEntry(media.id(), media.idMal(),
                media.title() == null ? null : media.title().romaji(),
                media.title() == null ? null : media.title().english(),
                media.synonyms() == null ? List.of() : media.synonyms(),
                media.genres() == null ? List.of() : media.genres(),
                tags, year, media.episodes(), media.averageScore(), media.season(), media.format(), media.source(), studio,
                chain.stream().anyMatch(e -> "PREQUEL".equals(e.relationType())),
                chain.stream().map(e -> e.node().id()).toList());
    }
}

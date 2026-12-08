package com.graso.anitrack.anime.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.graso.anitrack.anime.model.*;

import java.util.List;
import java.util.Optional;

public record AnimeResponse(
        int id,
        Integer malId,
        MediaTitle title,
        MediaStatus status,
        /** En español si hay traducción; si no, el original en inglés. */
        String description,
        /** Original de AniList (inglés). */
        String descriptionOriginal,
        boolean descriptionTranslated,
        FuzzyDate startDate,
        FuzzyDate endDate,
        MediaSeason season,
        Integer seasonYear,
        Integer episodes,
        Integer duration,
        String countryOfOrigin,
        MediaSource source,
        MediaTrailer trailer,
        MediaCoverImage coverImage,
        String bannerImage,
        List<String> genres,
        List<String> synonyms,
        Integer averageScore,
        Integer popularity,
        MediaRelations relations,
        String studio,
        @JsonProperty("isAdult") boolean isAdult,
        AiringSchedule nextAiringEpisode,
        List<MediaRanking> rankings,
        List<MediaTag> tags,
        List<StreamingLink> streamingLinks,
        PageResult<AnimeCharacter> characters,
        PageResult<StaffMember> staff
) {
    public static AnimeResponse from(Anime anime) {
        return from(anime, Optional.empty());
    }

    public static AnimeResponse from(Anime anime, Optional<String> translatedDescription) {
        return new AnimeResponse(
                anime.getId(),
                anime.getMalId(),
                anime.getTitle(),
                anime.getStatus(),
                translatedDescription.orElse(anime.getDescription()),
                anime.getDescription(),
                translatedDescription.isPresent(),
                anime.getStartDate(),
                anime.getEndDate(),
                anime.getSeason(),
                anime.getSeasonYear(),
                anime.getEpisodes(),
                anime.getDuration(),
                anime.getCountryOfOrigin(),
                anime.getSource(),
                anime.getTrailer(),
                anime.getCoverImage(),
                anime.getBannerImage(),
                anime.getGenres(),
                anime.getSynonyms(),
                anime.getAverageScore(),
                anime.getPopularity(),
                anime.getRelations(),
                anime.getStudio(),
                anime.isAdult(),
                anime.getNextAiringEpisode(),
                anime.getRankings(),
                anime.getTags(),
                anime.getStreamingLinks(),
                anime.getCharacters(),
                anime.getStaff()
        );
    }
}

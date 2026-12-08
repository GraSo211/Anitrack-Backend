package com.graso.anitrack.anime.controller.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.graso.anitrack.anime.model.*;
import com.graso.anitrack.translation.service.TranslationResult;

import java.util.List;

public record AnimeResponse(
        int id,
        Integer malId,
        MediaTitle title,
        MediaStatus status,
        /** En español si hay traducción; si no, el original en inglés. */
        String description,
        /** Original de AniList (inglés); solo cuando `description` es una traducción. */
        @JsonInclude(JsonInclude.Include.NON_NULL) String descriptionOriginal,
        boolean descriptionTranslated,
        /** No hay traducción todavía pero puede haberla en breve: no conviene cachear esta respuesta mucho tiempo. */
        boolean descriptionTranslationPending,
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
        return from(anime, TranslationResult.unavailable());
    }

    public static AnimeResponse from(Anime anime, TranslationResult translation) {
        boolean translated = translation.translation().isPresent();
        return new AnimeResponse(
                anime.getId(),
                anime.getMalId(),
                anime.getTitle(),
                anime.getStatus(),
                translation.translation().orElse(anime.getDescription()),
                translated ? anime.getDescription() : null,
                translated,
                translation.pending(),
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

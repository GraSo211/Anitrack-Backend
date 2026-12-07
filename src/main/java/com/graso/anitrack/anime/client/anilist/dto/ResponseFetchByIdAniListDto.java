package com.graso.anitrack.anime.client.anilist.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.graso.anitrack.anime.model.MediaType;

import java.util.List;

public record ResponseFetchByIdAniListDto(Data data) {

    public record Data(
            @JsonProperty("Media") Media media
    ) {

        public record Media(
                int id,
                Integer idMal,

                MediaType type,
                Title title,

                String description,

                CoverImage coverImage,
                String bannerImage,

                List<String> genres,
                List<String> synonyms,

                String status,
                String source,

                Integer episodes,
                Integer duration,
                Integer seasonYear,
                String season,

                StartDate startDate,
                EndDate endDate,

                Integer averageScore,
                Integer popularity,

                Boolean isAdult,

                Studios studios,
                NextAiringEpisode nextAiringEpisode,

                Relations relations,
                Trailer trailer,

                List<Ranking> rankings,
                List<MediaTagDto> tags,
                List<ExternalLink> externalLinks,
                Characters characters,
                Staff staff
        ) {
        }

        public record Title(
                String romaji,
                String english
        ) {
        }

        public record CoverImage(
                String extraLarge,
                String large,
                String medium,
                String color
        ) {
        }

        public record StartDate(
                Integer year,
                Integer month,
                Integer day
        ) {
        }

        public record EndDate(
                Integer year,
                Integer month,
                Integer day
        ) {
        }

        public record Trailer(
                String id,
                String site,
                String thumbnail
        ) {
        }

        public record Studios(
                List<StudioEdge> edges
        ) {
        }

        public record StudioEdge(
                boolean isMain,
                Studio node
        ) {
        }

        public record Studio(
                Long id,
                String name
        ) {
        }

        public record Relations(
                List<RelationEdge> edges
        ) {
        }

        public record RelationEdge(
                String relationType,
                Media node
        ) {
        }

        public record NextAiringEpisode(
                Integer id,
                Integer airingAt,
                Integer timeUntilAiring,
                Integer episode,
                Integer mediaId
        ) {
        }

        public record Ranking(
                Integer rank,
                String type,
                String format,
                Integer year,
                String season,
                Boolean allTime,
                String context
        ) {
        }

        public record MediaTagDto(
                Integer id,
                String name,
                Integer rank,
                String category,
                Boolean isGeneralSpoiler,
                Boolean isMediaSpoiler
        ) {
        }

        public record ExternalLink(
                Integer id,
                String site,
                String url,
                String type,
                String icon,
                String color,
                String language
        ) {
        }

        public record PageInfo(
                Integer total,
                Boolean hasNextPage
        ) {
        }

        public record PersonName(
                String full,
                @JsonProperty("native") String nativeName
        ) {
        }

        public record PersonImage(
                String large,
                String medium
        ) {
        }

        public record Person(
                int id,
                PersonName name,
                PersonImage image
        ) {
        }

        public record CharacterEdge(
                String role,
                Person node,
                List<Person> voiceActors
        ) {
        }

        public record Characters(
                PageInfo pageInfo,
                List<CharacterEdge> edges
        ) {
        }

        public record StaffEdge(
                String role,
                Person node
        ) {
        }

        public record Staff(
                PageInfo pageInfo,
                List<StaffEdge> edges
        ) {
        }
    }
}

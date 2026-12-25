package com.graso.anitrack.game.model;

import jakarta.persistence.*;
import lombok.*;

import java.util.List;

/** Anime que se puede buscar en los juegos. Se reemplaza entero en cada actualización semanal. */
@Getter
@Entity
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Table(name = "game_catalog_anime")
public class CatalogAnime {

    @Id
    private int anilistId;
    private Integer malId;

    @Column(length = 500)
    private String romaji;
    @Column(length = 500)
    private String english;

    @Convert(converter = StringListConverter.class)
    @Column(columnDefinition = "TEXT")
    private List<String> synonyms;
    @Convert(converter = StringListConverter.class)
    @Column(columnDefinition = "TEXT")
    private List<String> genres;
    @Convert(converter = StringListConverter.class)
    @Column(columnDefinition = "TEXT")
    private List<String> tags;

    @Column(name = "release_year")
    private Integer year;
    private Integer episodes;
    private Integer score;
    private String season;
    private String format;
    private String source;
    private String studio;

    private int popularityRank;
    private int franchiseId;
    private boolean sequel;

    public String title() {
        return romaji != null ? romaji : english;
    }
}

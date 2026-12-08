package com.graso.anitrack.translation.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.LocalDateTime;

/** Descripción de AniList ya traducida: se traduce una sola vez por anime y se reutiliza. */
@Getter
@Entity
@Table(name = "anime_description_translation")
public class DescriptionTranslation {

    /** Id de AniList. */
    @Id
    @Column(name = "anime_id")
    private Integer animeId;

    /** SHA-256 de (idioma destino + descripción original): si cambia, hay que volver a traducir. */
    @Column(name = "source_hash", nullable = false, length = 64)
    private String sourceHash;

    @Column(name = "translated_html", nullable = false, columnDefinition = "TEXT")
    private String translatedHtml;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected DescriptionTranslation() {
    }

    public DescriptionTranslation(Integer animeId, String sourceHash, String translatedHtml, LocalDateTime updatedAt) {
        this.animeId = animeId;
        this.sourceHash = sourceHash;
        this.translatedHtml = translatedHtml;
        this.updatedAt = updatedAt;
    }
}

package com.graso.anitrack.anime.client.anilist;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** Última respuesta buena de AniList a una consulta. */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Table(name = "anilist_response", indexes = @Index(columnList = "fetched_at"))
public class AniListResponse {

    /** Huella de la consulta y sus variables. */
    @Id
    @Column(length = 64)
    private String id;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String body;
    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;
}

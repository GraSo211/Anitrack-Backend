package com.graso.anitrack.recommendation.model;

/** Fecha de AniList: cualquier campo puede faltar. */
public record PartialDate(Integer year, Integer month, Integer day) {
}

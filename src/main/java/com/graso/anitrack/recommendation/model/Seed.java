package com.graso.anitrack.recommendation.model;

/** Anime de la lista del usuario usado como semilla. */
public record Seed(int malId, String title, double weight) {
}

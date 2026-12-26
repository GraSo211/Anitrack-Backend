package com.graso.anitrack.recap;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Arrays;
import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Lo que una cuenta corrigió de su año. Se guardan las diferencias con lo automático y no la lista final:
 * así lo que termine después de confirmar también entra.
 */
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "recap_choice")
public class RecapChoice {

    /** Cuenta de MyAnimeList y año. */
    @Id
    private String id;
    /** Ids de MyAnimeList separados por comas. */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String added = "";
    @Column(nullable = false, columnDefinition = "TEXT")
    private String removed = "";

    public RecapChoice(int malUserId, int year, Collection<Integer> added, Collection<Integer> removed) {
        this.id = key(malUserId, year);
        this.added = join(added);
        this.removed = join(removed);
    }

    public static String key(int malUserId, int year) {
        return malUserId + "-" + year;
    }

    public Set<Integer> added() {
        return split(added);
    }

    public Set<Integer> removed() {
        return split(removed);
    }

    private static String join(Collection<Integer> ids) {
        return ids.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    private static Set<Integer> split(String ids) {
        return ids.isEmpty() ? Set.of() : Arrays.stream(ids.split(",")).map(Integer::valueOf).collect(Collectors.toSet());
    }
}

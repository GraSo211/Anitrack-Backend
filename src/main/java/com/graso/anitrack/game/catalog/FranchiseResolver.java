package com.graso.anitrack.game.catalog;

import java.util.*;

/** Agrupa las temporadas conectadas por precuelas y secuelas; el id del grupo es el menor de sus ids. */
public final class FranchiseResolver {

    private FranchiseResolver() {
    }

    public static Map<Integer, Integer> resolve(Map<Integer, List<Integer>> links) {
        Map<Integer, Integer> parent = new HashMap<>();
        links.forEach((id, related) -> {
            parent.putIfAbsent(id, id);
            for (Integer other : related) {
                parent.putIfAbsent(other, other);
                int a = find(parent, id);
                int b = find(parent, other);
                parent.put(Math.max(a, b), Math.min(a, b));
            }
        });
        Map<Integer, Integer> franchises = new HashMap<>();
        for (Integer id : List.copyOf(parent.keySet())) {
            franchises.put(id, find(parent, id));
        }
        return franchises;
    }

    private static int find(Map<Integer, Integer> parent, int id) {
        while (parent.get(id) != id) {
            id = parent.get(id);
        }
        return id;
    }
}

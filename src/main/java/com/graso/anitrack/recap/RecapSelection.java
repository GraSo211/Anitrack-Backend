package com.graso.anitrack.recap;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Qué animes completados se vieron en un año. MyAnimeList solo lo sabe si hay fecha de fin. */
public final class RecapSelection {

    /** Tantos cambios en un mismo día son una importación, no animes que se terminaron. */
    private static final int BULK_DAY = 30;

    public enum Reason {
        /** Terminado ese año o, sin fecha, estrenado ese año. */
        SURE,
        /** Sin fecha, pero con un cambio suelto ese año. */
        MAYBE,
        OTHER
    }

    private RecapSelection() {
    }

    public static Map<Integer, Reason> reasons(List<RecapEntry> list, int year) {
        List<RecapEntry> completed = list.stream().filter(RecapEntry::counts).toList();
        Map<String, Long> changesByDay = completed.stream().map(RecapSelection::updatedDay)
                .collect(Collectors.groupingBy(day -> day, Collectors.counting()));
        Map<Integer, Reason> reasons = new HashMap<>();
        for (RecapEntry entry : completed) {
            reasons.put(entry.id(), reason(entry, String.valueOf(year), changesByDay));
        }
        return reasons;
    }

    private static Reason reason(RecapEntry entry, String year, Map<String, Long> changesByDay) {
        if (entry.finishDate() != null) return entry.finishDate().startsWith(year) ? Reason.SURE : Reason.OTHER;
        if (String.valueOf(entry.premiereYear()).equals(year)) return Reason.SURE;
        String day = updatedDay(entry);
        return day.startsWith(year) && changesByDay.get(day) < BULK_DAY ? Reason.MAYBE : Reason.OTHER;
    }

    private static String updatedDay(RecapEntry entry) {
        String updatedAt = entry.updatedAt();
        return updatedAt == null || updatedAt.length() < 10 ? "" : updatedAt.substring(0, 10);
    }
}

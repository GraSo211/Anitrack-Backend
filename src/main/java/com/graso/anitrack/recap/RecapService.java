package com.graso.anitrack.recap;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.graso.anitrack.game.GameClock;
import com.graso.anitrack.game.model.GamePlayer;
import com.graso.anitrack.game.model.GameType;
import com.graso.anitrack.game.play.MalIdentityResolver;
import com.graso.anitrack.game.play.MalIdentityResolver.MalIdentity;
import com.graso.anitrack.game.ranking.RankingService;
import com.graso.anitrack.game.repository.GamePlayerRepository;
import com.graso.anitrack.publiclist.PublicDataException;
import com.graso.anitrack.recap.RecapSelection.Reason;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Month;
import java.util.*;

@Service
@RequiredArgsConstructor
public class RecapService {

    private static final int FIRST_YEAR = 2026;

    public record Option(int id, String title, String cover, int score, Reason reason, boolean selected) {
    }

    /** {@code recap} es null hasta que su dueño confirma qué vio, o si no dejó ningún anime. */
    public record RecapView(int year, String username, boolean confirmed, List<Option> options, Recap recap) {
    }

    public record Recap(@JsonUnwrapped RecapSummary summary, Games games) {
    }

    /** {@code favorite} es el juego con más partidas. */
    public record Games(int played, int bestStreak, int anidlesSolved, String favorite) {
    }

    private record GameCount(GameType type, int played, int solved) {
    }

    private final MalIdentityResolver identityResolver;
    private final RecapListClient listClient;
    private final RecapChoiceRepository repository;
    private final GamePlayerRepository playerRepository;
    private final RankingService rankingService;
    private final JdbcTemplate jdbc;
    private final GameClock clock;

    public RecapView find(String token, int year) {
        requireOpen(year);
        MalIdentity owner = identityResolver.resolve(token);
        return view(owner, year, listClient.read(token), repository.findById(RecapChoice.key(owner.id(), year)).orElse(null));
    }

    public RecapView confirm(String token, int year, Collection<Integer> animeIds) {
        requireOpen(year);
        MalIdentity owner = identityResolver.resolve(token);
        List<RecapEntry> list = listClient.read(token);
        List<Integer> added = new ArrayList<>();
        List<Integer> removed = new ArrayList<>();
        Set<Integer> wanted = new HashSet<>(animeIds);
        RecapSelection.reasons(list, year).forEach((id, reason) -> {
            if (wanted.contains(id) && reason != Reason.SURE) added.add(id);
            if (!wanted.contains(id) && reason == Reason.SURE) removed.add(id);
        });
        return view(owner, year, list, repository.save(new RecapChoice(owner.id(), year, added, removed)));
    }

    /** El recap de un año se abre en diciembre y no se cierra. */
    private void requireOpen(int year) {
        LocalDate today = clock.today();
        int last = today.getMonth() == Month.DECEMBER ? today.getYear() : today.getYear() - 1;
        if (year < FIRST_YEAR || year > last) {
            throw new PublicDataException(HttpStatus.NOT_FOUND, "No hay un recap de ese año");
        }
    }

    private RecapView view(MalIdentity owner, int year, List<RecapEntry> list, RecapChoice choice) {
        Map<Integer, Reason> reasons = RecapSelection.reasons(list, year);
        Set<Integer> selected = new HashSet<>();
        reasons.forEach((id, reason) -> {
            boolean automatic = reason == Reason.SURE && (choice == null || !choice.removed().contains(id));
            if (automatic || (choice != null && choice.added().contains(id))) selected.add(id);
        });
        List<Option> options = list.stream().filter(entry -> reasons.containsKey(entry.id()))
                .sorted(Comparator.comparing(RecapEntry::title, String.CASE_INSENSITIVE_ORDER))
                .map(entry -> new Option(entry.id(), entry.title(), entry.cover(), entry.score(),
                        reasons.get(entry.id()), selected.contains(entry.id())))
                .toList();
        Recap recap = choice == null || selected.isEmpty() ? null : new Recap(
                RecapSummary.of(list.stream().filter(entry -> selected.contains(entry.id())).toList()), games(owner.id(), year));
        return new RecapView(year, owner.username(), choice != null, options, recap);
    }

    private Games games(int malUserId, int year) {
        LocalDate from = LocalDate.of(year, 1, 1);
        LocalDate to = LocalDate.of(year, 12, 31);
        GamePlayer player = playerRepository.findByMalUserId(malUserId).orElse(null);
        if (player == null) return null;
        List<GameCount> counts = jdbc.query("""
                select c.game_type, count(*) as played, sum(case when g.score > 0 then 1 else 0 end) as solved
                from game_play g
                join game_daily_challenge c on c.id = g.challenge_id
                where g.player_id = ? and g.finished = true and c.challenge_day between ? and ?
                group by c.game_type
                order by count(*) desc, c.game_type
                """, (row, i) -> new GameCount(GameType.valueOf(row.getString("game_type")), row.getInt("played"), row.getInt("solved")),
                player.getId(), from, to);
        return counts.isEmpty() ? null : new Games(
                counts.stream().mapToInt(GameCount::played).sum(),
                rankingService.bestStreak(player, from, to),
                counts.stream().filter(count -> count.type() == GameType.ANIDLE).mapToInt(GameCount::solved).sum(),
                counts.getFirst().type().slug());
    }
}

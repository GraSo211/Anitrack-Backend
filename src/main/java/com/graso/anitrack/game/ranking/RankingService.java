package com.graso.anitrack.game.ranking;

import com.graso.anitrack.game.GameClock;
import com.graso.anitrack.game.model.GamePlayer;
import com.graso.anitrack.game.model.GameType;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class RankingService {

    private static final int TOP = 50;

    /** Suma por cuenta de las partidas terminadas de un juego entre dos días, con su puesto. */
    private static final String RANKED = """
            select t.player_id, t.username, t.picture, t.total, rank() over (order by t.total desc) as place
            from (
                select p.id as player_id, p.username, p.picture, sum(g.score) as total
                from game_play g
                join game_player p on p.id = g.player_id
                join game_daily_challenge c on c.id = g.challenge_id
                where p.mal_user_id is not null and g.finished = true
                  and c.game_type = ? and c.challenge_day between ? and ?
                group by p.id, p.username, p.picture
            ) t
            """;

    private static final RowMapper<RankingEntry> ENTRY = (row, i) -> new RankingEntry(
            row.getInt("place"), row.getString("username"), row.getString("picture"), row.getInt("total"));

    private final JdbcTemplate jdbc;
    private final GameClock clock;

    public RankingResponse top(GameType type, RankingPeriod period, GamePlayer me) {
        LocalDate today = clock.today();
        List<RankingEntry> entries = jdbc.query(
                "select * from (" + RANKED + ") r order by r.place, lower(r.username) limit " + TOP,
                ENTRY, type.name(), period.from(today), today);
        return new RankingResponse(entries, me == null ? null : entryOf(type, period, me));
    }

    /** Mi puesto; {@code null} si soy invitado o no terminé ninguna partida en ese período. */
    public RankingEntry entryOf(GameType type, RankingPeriod period, GamePlayer player) {
        if (!player.isAccount()) {
            return null;
        }
        LocalDate today = clock.today();
        return jdbc.query("select * from (" + RANKED + ") r where r.player_id = ?",
                ENTRY, type.name(), period.from(today), today, player.getId()).stream().findFirst().orElse(null);
    }

    /** Días seguidos con al menos un juego terminado. Hoy suma si ya se jugó, pero no corta si falta. */
    public int streak(GamePlayer player) {
        Set<LocalDate> played = new HashSet<>(jdbc.queryForList("""
                select distinct c.challenge_day from game_play g
                join game_daily_challenge c on c.id = g.challenge_id
                where g.player_id = ? and g.finished = true
                """, LocalDate.class, player.getId()));
        if (played.isEmpty()) {
            return 0;
        }
        LocalDate first = played.stream().min(LocalDate::compareTo).orElseThrow();
        Set<LocalDate> daysWithGames = new HashSet<>(jdbc.queryForList("""
                select distinct c.challenge_day from game_daily_challenge c
                join game_challenge_round r on r.challenge_id = c.id
                where c.challenge_day >= ?
                """, LocalDate.class, first));

        LocalDate today = clock.today();
        int streak = played.contains(today) ? 1 : 0;
        for (LocalDate day = today.minusDays(1); !day.isBefore(first); day = day.minusDays(1)) {
            if (played.contains(day)) {
                streak++;
            } else if (daysWithGames.contains(day)) {
                break;
            }
        }
        return streak;
    }

    /** La racha más larga entre dos días. Como en {@link #streak}, un día sin juegos no la corta. */
    public int bestStreak(GamePlayer player, LocalDate from, LocalDate to) {
        List<Boolean> days = jdbc.query("""
                select c.challenge_day, max(case when g.finished = true then 1 else 0 end) as played
                from game_daily_challenge c
                left join game_play g on g.challenge_id = c.id and g.player_id = ?
                where c.challenge_day between ? and ?
                  and (g.finished = true or exists (select 1 from game_challenge_round r where r.challenge_id = c.id))
                group by c.challenge_day
                order by c.challenge_day
                """, (row, i) -> row.getInt("played") == 1, player.getId(), from, to);
        int best = 0;
        int current = 0;
        for (boolean played : days) {
            current = played ? current + 1 : 0;
            best = Math.max(best, current);
        }
        return best;
    }
}

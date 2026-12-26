package com.graso.anitrack.profile;

import com.graso.anitrack.game.model.GameType;
import com.graso.anitrack.game.play.MalIdentityResolver;
import com.graso.anitrack.game.play.MalIdentityResolver.MalIdentity;
import com.graso.anitrack.game.ranking.RankingService;
import com.graso.anitrack.game.repository.GamePlayerRepository;
import com.graso.anitrack.publiclist.PublicDataException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PublicProfileService {

    public record Settings(String username, boolean enabled, boolean showGames, List<Integer> favorites) {
    }

    /** {@code list} es null si la lista es privada; {@code games}, si no jugó o prefirió no mostrarlo. */
    public record ProfileView(String username, String picture, ListSummary list, Games games) {
    }

    public record Games(int streak, List<GameResult> results) {
    }

    public record GameResult(String game, int played, int best) {
    }

    private final MalIdentityResolver identityResolver;
    private final PublicProfileRepository repository;
    private final ListSummaryService summaries;
    private final GamePlayerRepository playerRepository;
    private final RankingService rankingService;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    /** De paso pone al día el nombre y la foto, que pueden cambiar en MyAnimeList. */
    public Settings settings(String token) {
        MalIdentity owner = identityResolver.resolve(token);
        return repository.findById(owner.id())
                .map(profile -> share(owner, profile.isShowGames(), null))
                .orElseGet(() -> new Settings(owner.username(), false, true, List.of()));
    }

    /** @param favorites null deja los que había */
    public Settings share(String token, boolean showGames, List<Integer> favorites) {
        return share(identityResolver.resolve(token), showGames, favorites);
    }

    private Settings share(MalIdentity owner, boolean showGames, List<Integer> favorites) {
        return transaction.execute(status -> {
            repository.releaseName(PublicProfile.key(owner.username()), owner.id());
            PublicProfile profile = repository.findById(owner.id())
                    .orElseGet(() -> new PublicProfile(owner.id(), Instant.now()));
            profile.update(owner.username(), owner.picture(), showGames);
            if (favorites != null) profile.chooseFavorites(favorites);
            repository.save(profile);
            return new Settings(owner.username(), true, showGames, profile.getFavorites());
        });
    }

    public void hide(String token) {
        int owner = identityResolver.resolve(token).id();
        transaction.executeWithoutResult(status -> repository.remove(owner));
    }

    public ProfileView find(String username) {
        PublicProfile profile = repository.findByUsernameKey(PublicProfile.key(username))
                .orElseThrow(() -> new PublicDataException(HttpStatus.NOT_FOUND, "Perfil no encontrado"));
        return new ProfileView(profile.getUsername(), profile.getPicture(), list(profile),
                profile.isShowGames() ? games(profile.getMalUserId()) : null);
    }

    private ListSummary list(PublicProfile profile) {
        try {
            return summaries.summarize(profile.getUsernameKey(), profile.getFavorites());
        } catch (PublicDataException e) {
            if (e.getStatus() == HttpStatus.FORBIDDEN) return null;
            throw e;
        }
    }

    private Games games(int malUserId) {
        return playerRepository.findByMalUserId(malUserId).map(player -> {
            List<GameResult> results = jdbc.query("""
                    select c.game_type, count(*) as played, max(g.score) as best
                    from game_play g
                    join game_daily_challenge c on c.id = g.challenge_id
                    where g.player_id = ? and g.finished = true
                    group by c.game_type
                    order by c.game_type
                    """, (row, i) -> new GameResult(GameType.valueOf(row.getString("game_type")).slug(),
                    row.getInt("played"), row.getInt("best")), player.getId());
            return results.isEmpty() ? null : new Games(rankingService.streak(player), results);
        }).orElse(null);
    }
}

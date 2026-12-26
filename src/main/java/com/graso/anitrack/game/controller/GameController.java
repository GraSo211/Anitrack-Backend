package com.graso.anitrack.game.controller;

import com.graso.anitrack.game.GameClock;
import com.graso.anitrack.game.catalog.CatalogOption;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.catalog.CharacterNameService;
import com.graso.anitrack.game.challenge.ChallengeService;
import com.graso.anitrack.game.controller.dto.*;
import com.graso.anitrack.game.media.Media;
import com.graso.anitrack.game.media.MediaService;
import com.graso.anitrack.game.model.*;
import com.graso.anitrack.game.play.*;
import com.graso.anitrack.game.ranking.*;
import com.graso.anitrack.game.repository.GamePlayRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/games")
@Tag(name = "Games", description = "Juegos diarios")
@RequiredArgsConstructor
public class GameController {

    private static final String GUEST = "X-Guest-Id";
    private static final int MAX_QUERY = 80;
    private static final int MAX_OPTIONS = 8;
    private static final int MAX_NAMES = 12;

    private final PlayerService playerService;
    private final PlayService playService;
    private final ChallengeService challengeService;
    private final RankingService rankingService;
    private final CatalogService catalogService;
    private final CharacterNameService characterNameService;
    private final MediaService mediaService;
    private final PlayRateLimiter rateLimiter;
    private final GamePlayRepository playRepository;
    private final GameClock clock;

    @GetMapping("/today")
    public TodayResponse today(@CookieValue(value = "access_token", required = false) String token,
                               @RequestHeader(value = GUEST, required = false) UUID guestId) {
        LocalDate day = clock.today();
        Optional<GamePlayer> player = playerService.find(token, guestId);
        Map<GameType, GamePlay> plays = player.map(p -> playRepository.findByPlayerIdAndChallengeDay(p.getId(), day))
                .orElse(List.of()).stream()
                .collect(Collectors.toMap(p -> p.getChallenge().getGameType(), Function.identity()));

        List<TodayResponse.GameToday> games = Arrays.stream(GameType.values()).map(type -> {
            GamePlay play = plays.get(type);
            RankingEntry mine = play != null && play.isFinished()
                    ? rankingService.entryOf(type, RankingPeriod.TODAY, player.orElseThrow()) : null;
            return new TodayResponse.GameToday(type.slug(),
                    challengeService.getOrCreate(type, day).isAvailable(),
                    play == null ? TodayResponse.Status.NEW
                            : play.isFinished() ? TodayResponse.Status.FINISHED : TodayResponse.Status.IN_PROGRESS,
                    play == null ? null : play.getScore(),
                    mine == null ? null : mine.position());
        }).toList();
        return new TodayResponse(day, clock.nextReset(), player.map(rankingService::streak).orElse(0), games);
    }

    @PostMapping("/{slug}/play")
    public PlayResponse play(@PathVariable("slug") String slug,
                             @CookieValue(value = "access_token", required = false) String token,
                             @RequestHeader(value = GUEST, required = false) UUID guestId) {
        GameType type = GameType.fromSlug(slug);
        return playService.start(playerService.resolve(token, guestId), type);
    }

    @PostMapping("/plays/{playId}/submit")
    public PlayResponse submit(@PathVariable("playId") UUID playId,
                               @Valid @RequestBody SubmitRequest request,
                               @CookieValue(value = "access_token", required = false) String token,
                               @RequestHeader(value = GUEST, required = false) UUID guestId) {
        return playService.submit(playerService.resolve(token, guestId), playId,
                request.requestId(), request.round(), request.toSubmission());
    }

    @GetMapping("/{slug}/ranking")
    public RankingResponse ranking(@PathVariable("slug") String slug,
                                   @RequestParam(value = "period", defaultValue = "hoy") String period,
                                   @CookieValue(value = "access_token", required = false) String token,
                                   @RequestHeader(value = GUEST, required = false) UUID guestId) {
        return rankingService.top(GameType.fromSlug(slug), RankingPeriod.fromSlug(period),
                playerService.find(token, guestId).orElse(null));
    }

    @GetMapping("/catalog")
    public List<CatalogOption> catalog(@RequestParam("q") String query,
                                       @RequestHeader(value = GUEST, required = false) UUID guestId,
                                       HttpServletRequest request) {
        if (query.length() > MAX_QUERY) {
            throw new IllegalArgumentException("Búsqueda demasiado larga");
        }
        rateLimiter.check("search:" + (guestId != null ? guestId : request.getRemoteAddr()), PlayRateLimiter.SEARCHES_PER_MINUTE);
        return catalogService.search(query, MAX_OPTIONS);
    }

    /** Nombres de personajes que empiezan con lo escrito. */
    @GetMapping("/characters")
    public List<String> characters(@RequestParam("q") String query,
                                   @RequestHeader(value = GUEST, required = false) UUID guestId,
                                   HttpServletRequest request) {
        if (query.length() > MAX_QUERY) {
            throw new IllegalArgumentException("Búsqueda demasiado larga");
        }
        rateLimiter.check("search:" + (guestId != null ? guestId : request.getRemoteAddr()), PlayRateLimiter.SEARCHES_PER_MINUTE);
        return characterNameService.search(query, MAX_NAMES);
    }

    @GetMapping("/media/{token}")
    public ResponseEntity<byte[]> media(@PathVariable("token") UUID token) {
        Media media = mediaService.load(token);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(media.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(media.bytes());
    }
}

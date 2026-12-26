package com.graso.anitrack.game.controller;

import com.graso.anitrack.administrator.service.AdminUserService;
import com.graso.anitrack.game.GameClock;
import com.graso.anitrack.game.catalog.CatalogOption;
import com.graso.anitrack.game.challenge.ChallengeService;
import com.graso.anitrack.game.controller.dto.AdminGameDtos.*;
import com.graso.anitrack.game.engine.GameEngine;
import com.graso.anitrack.game.engine.RoundState;
import com.graso.anitrack.game.material.MaterialProvider;
import com.graso.anitrack.game.material.MaterialReviewService;
import com.graso.anitrack.game.material.MaterialService;
import com.graso.anitrack.game.model.*;
import com.graso.anitrack.game.repository.DailyChallengeRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;

/** Panel de juegos: revisar material, ver cuánto queda y controlar los retos armados. */
@RestController
@RequestMapping("/api/v1/admin/games")
@RequiredArgsConstructor
public class AdminGameController {

    private final AdminUserService adminUserService;
    private final MaterialReviewService reviewService;
    private final MaterialService materialService;
    private final ChallengeService challengeService;
    private final DailyChallengeRepository challengeRepository;
    private final List<GameEngine> engines;
    private final GameClock clock;

    @GetMapping("/materials")
    public MaterialPageResponse materials(@CookieValue("access_token") String token, @RequestParam("game") String game,
                                          @RequestParam(name = "status", defaultValue = "PENDING") MaterialStatus status,
                                          @RequestParam(name = "page", defaultValue = "0") @Min(0) int page) {
        adminUserService.requireAdmin(token);
        GameType type = GameType.fromSlug(game);
        Optional<MaterialProvider> provider = materialService.provider(type);
        if (provider.isEmpty()) {
            return new MaterialPageResponse(0, List.of());
        }
        MaterialReviewService.Page found = reviewService.list(type, status, page);
        return new MaterialPageResponse(found.total(), found.entries().stream().map(e -> new MaterialResponse(
                e.material().getId(), e.material().getStatus(), e.difficulty(), e.material().getLastUsedOn(),
                CatalogOption.from(e.anime()), provider.get().preview(e.material().getPayload()))).toList());
    }

    @PatchMapping("/materials/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void review(@CookieValue("access_token") String token, @PathVariable("id") UUID id, @Valid @RequestBody StatusRequest request) {
        adminUserService.requireAdmin(token);
        reviewService.changeStatus(id, request.status());
    }

    @GetMapping("/stock")
    public List<StockResponse> stock(@CookieValue("access_token") String token) {
        adminUserService.requireAdmin(token);
        return Arrays.stream(GameType.values()).map(t -> new StockResponse(t.slug(), reviewService.daysLeft(t))).toList();
    }

    /** Solo muestra lo que ya está armado: el reto de mañana se prepara por la tarde. */
    @GetMapping("/challenges")
    public List<ChallengeResponse> challenges(@CookieValue("access_token") String token, @RequestParam("day") String day) {
        adminUserService.requireAdmin(token);
        LocalDate date = switch (day) {
            case "hoy" -> clock.today();
            case "manana" -> clock.today().plusDays(1);
            default -> throw new IllegalArgumentException("El día debe ser hoy o manana");
        };
        return challengeRepository.findByDay(date).stream().filter(DailyChallenge::isAvailable)
                .sorted(Comparator.comparing(DailyChallenge::getGameType)).map(this::toResponse).toList();
    }

    @PostMapping("/challenges/{roundId}/replace")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void replace(@CookieValue("access_token") String token, @PathVariable("roundId") UUID roundId) {
        adminUserService.requireAdmin(token);
        challengeService.replaceRound(roundId);
    }

    private ChallengeResponse toResponse(DailyChallenge challenge) {
        GameEngine engine = engines.stream().filter(e -> e.type() == challenge.getGameType()).findFirst().orElseThrow();
        boolean replaceable = challengeService.isReplaceable(challenge);
        // con todas las pistas a la vista
        RoundState everything = new RoundState(GameRules.LEVEL_POINTS.size() - 1, 0, false, List.of(), List.of());
        return new ChallengeResponse(challenge.getGameType().slug(), challenge.getRounds().stream().map(r -> new RoundResponse(
                r.getId(), r.getPosition(), r.getDifficulty(), r.isAutomatic(), r.isVoided(), replaceable,
                engine.view(r.getPayload(), everything), engine.solution(r.getPayload(), everything))).toList());
    }
}

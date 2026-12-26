package com.graso.anitrack.game.play;

import com.graso.anitrack.game.GameClock;
import com.graso.anitrack.game.model.GamePlay;
import com.graso.anitrack.game.model.GamePlayer;
import com.graso.anitrack.game.play.MalIdentityResolver.MalIdentity;
import com.graso.anitrack.game.repository.GamePlayRepository;
import com.graso.anitrack.game.repository.GamePlayerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

@Service
@Slf4j
@RequiredArgsConstructor
public class PlayerService {

    private final MalIdentityResolver identityResolver;
    private final GamePlayerRepository playerRepository;
    private final GamePlayRepository playRepository;
    private final GameClock clock;
    private final TransactionTemplate transactionTemplate;

    /** El jugador de esta petición; lo crea si es la primera vez. */
    public GamePlayer resolve(String token, UUID guestId) {
        Optional<MalIdentity> identity = identity(token);
        if (identity.isPresent()) {
            return retryOnRace(() -> accountFor(identity.get(), guestId));
        }
        if (guestId == null) {
            throw new IllegalArgumentException("No se pudo identificar al jugador");
        }
        return retryOnRace(() -> playerRepository.findByGuestId(guestId)
                .orElseGet(() -> playerRepository.saveAndFlush(GamePlayer.guest(guestId))));
    }

    /** Como {@link #resolve}, pero no registra a quien solo está mirando. */
    public Optional<GamePlayer> find(String token, UUID guestId) {
        Optional<MalIdentity> identity = identity(token);
        Optional<GamePlayer> guest = guestId == null ? Optional.empty() : playerRepository.findByGuestId(guestId);
        if (identity.isEmpty()) {
            return guest;
        }
        if (guest.isPresent() || playerRepository.findByMalUserId(identity.get().id()).isPresent()) {
            return Optional.of(resolve(token, guestId));
        }
        return Optional.empty();
    }

    private Optional<MalIdentity> identity(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(identityResolver.resolve(token));
        } catch (RuntimeException e) {
            log.warn("No se pudo validar la sesión con MyAnimeList; se sigue como invitado: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private GamePlayer accountFor(MalIdentity identity, UUID guestId) {
        GamePlayer account = playerRepository.findByMalUserId(identity.id()).orElse(null);
        if (account == null) {
            account = playerRepository.saveAndFlush(
                    GamePlayer.account(identity.id(), identity.username(), identity.picture()));
        } else if (account.updateProfile(identity.username(), identity.picture())) {
            account = playerRepository.save(account);
        }
        if (guestId != null) {
            claimGuestPlays(guestId, account);
        }
        return account;
    }

    private void claimGuestPlays(UUID guestId, GamePlayer account) {
        LocalDate today = clock.today();
        playerRepository.findByGuestId(guestId).ifPresent(guest -> {
            claimDay(guest, account, today);
            if (clock.isGracePeriod()) {
                claimDay(guest, account, today.minusDays(1));
            }
        });
    }

    private void claimDay(GamePlayer guest, GamePlayer account, LocalDate day) {
        for (GamePlay play : playRepository.findByPlayerIdAndChallengeDay(guest.getId(), day)) {
            if (playRepository.findByPlayerIdAndChallengeId(account.getId(), play.getChallenge().getId()).isEmpty()) {
                play.transferTo(account);
            }
        }
    }

    /** Dos peticiones simultáneas pueden crear lo mismo: la que pierde vuelve a leer. */
    private GamePlayer retryOnRace(Supplier<GamePlayer> action) {
        try {
            return transactionTemplate.execute(status -> action.get());
        } catch (DataIntegrityViolationException e) {
            return transactionTemplate.execute(status -> action.get());
        }
    }
}

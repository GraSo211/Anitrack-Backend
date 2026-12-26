package com.graso.anitrack.game.play;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.graso.anitrack.user.client.myanimelist.MyAnimeListUserClient;
import com.graso.anitrack.user.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

/** Confirma con MyAnimeList de quién es un token. Solo se recuerdan las respuestas correctas. */
@Component
@RequiredArgsConstructor
public class MalIdentityResolver {

    public record MalIdentity(int id, String username, String picture) {
    }

    private final MyAnimeListUserClient malUserClient;
    /** Última identidad confirmada: una caída de MyAnimeList no debe dejar a nadie fuera de su partida. */
    private final Cache<String, MalIdentity> lastKnown = Caffeine.newBuilder()
            .maximumSize(5000).expireAfterWrite(Duration.ofHours(12)).build();

    @Cacheable(value = "gameIdentityCache", key = "T(com.graso.anitrack.game.play.MalIdentityResolver).hash(#token)")
    public MalIdentity resolve(String token) {
        String key = hash(token);
        try {
            MalIdentity identity = ask(token);
            lastKnown.put(key, identity);
            return identity;
        } catch (WebClientResponseException.Unauthorized e) {
            lastKnown.invalidate(key);
            throw e;
        } catch (RuntimeException e) {
            MalIdentity known = lastKnown.getIfPresent(key);
            if (known == null) {
                throw e;
            }
            return known;
        }
    }

    private MalIdentity ask(String token) {
        User user = malUserClient.getMyUser(token);
        if (user == null || user.getId() == null) {
            throw new IllegalStateException("MyAnimeList no devolvió el usuario");
        }
        return new MalIdentity(user.getId(), user.getName(), user.getPicture());
    }

    public static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

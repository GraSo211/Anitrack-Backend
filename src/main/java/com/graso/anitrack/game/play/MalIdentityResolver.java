package com.graso.anitrack.game.play;

import com.graso.anitrack.user.client.myanimelist.MyAnimeListUserClient;
import com.graso.anitrack.user.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Confirma con MyAnimeList de quién es un token. Solo se recuerdan las respuestas correctas. */
@Component
@RequiredArgsConstructor
public class MalIdentityResolver {

    public record MalIdentity(int id, String username, String picture) {
    }

    private final MyAnimeListUserClient malUserClient;

    @Cacheable(value = "gameIdentityCache", key = "T(com.graso.anitrack.game.play.MalIdentityResolver).hash(#token)")
    public MalIdentity resolve(String token) {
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

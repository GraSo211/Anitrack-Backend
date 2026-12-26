package com.graso.anitrack.profile;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface PublicProfileRepository extends JpaRepository<PublicProfile, Integer> {
    Optional<PublicProfile> findByUsernameKey(String usernameKey);

    /** MyAnimeList deja reusar nombres: si alguien tiene este ahora, quien lo tenía antes lo perdió. */
    @Modifying
    @Query("delete from PublicProfile p where p.usernameKey = :usernameKey and p.malUserId <> :owner")
    void releaseName(String usernameKey, Integer owner);

    @Modifying
    @Query("delete from PublicProfile p where p.malUserId = :malUserId")
    void remove(Integer malUserId);
}

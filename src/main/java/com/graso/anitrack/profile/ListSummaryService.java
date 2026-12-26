package com.graso.anitrack.profile;

import com.graso.anitrack.publiclist.PublicListClient;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ListSummaryService {

    private final PublicListClient publicListClient;

    /** Los favoritos son parte de la clave: al cambiarlos, el perfil los muestra enseguida. */
    @Cacheable("publicSummaryCache")
    public ListSummary summarize(String usernameKey, List<Integer> favorites) {
        return ListSummary.of(publicListClient.readList(usernameKey), favorites);
    }
}

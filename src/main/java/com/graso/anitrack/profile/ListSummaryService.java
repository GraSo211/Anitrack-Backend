package com.graso.anitrack.profile;

import com.graso.anitrack.publiclist.PublicListClient;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ListSummaryService {

    private final PublicListClient publicListClient;

    @Cacheable("publicSummaryCache")
    public ListSummary summarize(String usernameKey) {
        return ListSummary.of(publicListClient.readList(usernameKey));
    }
}

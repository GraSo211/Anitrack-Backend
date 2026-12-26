package com.graso.anitrack.animelist.service;

import com.graso.anitrack.animelist.client.myanimelist.MyAnimeListAnimeListClient;
import com.graso.anitrack.animelist.model.AnimeList;
import com.graso.anitrack.animelist.model.AnimeStatus;
import com.graso.anitrack.animelist.model.ListStatusUpdate;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
public class AnimeListService {
    private final MyAnimeListAnimeListClient myAnimeListAnimeListClient;

    public AnimeList getAnimeListUseCase(String token, String status) {
        return myAnimeListAnimeListClient.getAnimeList(token, status);
    }

    public AnimeStatus getAnimeListStatus(String token, int id) {
        return myAnimeListAnimeListClient.getAnimeStatus(token, id);
    }

    public AnimeStatus addAnimeToList(String token, int id) {
        return myAnimeListAnimeListClient.addAnimeToList(token, id);
    }

    public AnimeStatus updateListStatus(String token, int id, ListStatusUpdate update) {
        return myAnimeListAnimeListClient.updateListStatus(token, id, update);
    }

    public void deleteFromList(String token, int id) {
        myAnimeListAnimeListClient.deleteFromList(token, id);
    }
}

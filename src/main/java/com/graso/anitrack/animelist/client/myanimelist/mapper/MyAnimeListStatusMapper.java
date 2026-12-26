package com.graso.anitrack.animelist.client.myanimelist.mapper;

import com.graso.anitrack.animelist.client.myanimelist.dto.ResponseAnimeStatusRequest;
import com.graso.anitrack.animelist.client.myanimelist.dto.ResponseAnimeToListRequest;
import com.graso.anitrack.animelist.model.AnimeStatus;
import org.springframework.stereotype.Component;

@Component
public class MyAnimeListStatusMapper {

    public AnimeStatus toAnimeStatus(ResponseAnimeStatusRequest response) {

        if (response == null || response.my_list_status() == null) {
            return new AnimeStatus(
                    null,
                    0,
                    0,
                    false,
                    0,
                    "",
                    null,
                    null
            );
        }

        ResponseAnimeStatusRequest.MyListStatus status = response.my_list_status();

        return new AnimeStatus(
                status.status(),
                status.score(),
                status.num_episodes_watched(),
                status.is_rewatching(),
                status.num_times_rewatched() != null ? status.num_times_rewatched() : 0,
                status.comments() != null ? status.comments() : "",
                status.start_date(),
                status.finish_date()
        );
    }

    public AnimeStatus fromAnimeToListToAnimeStatus(ResponseAnimeToListRequest response) {

        if (response == null) {
            throw new IllegalArgumentException("Response cannot be null");
        }

        if (response.status() == null) {
            throw new IllegalStateException("Status is required but was null");
        }

        return new AnimeStatus(
                response.status(),
                response.score() != null ? response.score() : 0,
                response.numEpisodesWatched() != null ? response.numEpisodesWatched() : 0,
                response.isRewatching() != null ? response.isRewatching() : false,
                response.numTimesRewatched() != null ? response.numTimesRewatched() : 0,
                response.comments() != null ? response.comments() : "",
                response.startDate(),
                response.finishDate()
        );
    }
}

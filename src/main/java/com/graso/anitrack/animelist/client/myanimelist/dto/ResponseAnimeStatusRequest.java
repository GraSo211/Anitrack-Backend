package com.graso.anitrack.animelist.client.myanimelist.dto;

public record ResponseAnimeStatusRequest(
        int id,
        String title,
        MainPicture main_picture,
        MyListStatus my_list_status
) {

    public record MainPicture(
            String medium,
            String large
    ) {
    }

    public record MyListStatus(
            String status,
            int score,
            int num_episodes_watched,
            boolean is_rewatching,
            String updated_at,
            Integer num_times_rewatched,
            String comments,
            String start_date,
            String finish_date
    ) {
    }
}

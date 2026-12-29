package pt.adrianojlt.modb.playback.dto;

import java.util.List;

public record SeriesEpisodesResponse(
        String source,
        String sourceLabel,
        List<EpisodeItem> episodes) {
}

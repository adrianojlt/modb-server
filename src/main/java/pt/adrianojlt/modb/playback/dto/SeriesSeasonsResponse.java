package pt.adrianojlt.modb.playback.dto;

import java.util.List;

public record SeriesSeasonsResponse(
        String source,
        String sourceLabel,
        List<SeasonItem> seasons) {
}

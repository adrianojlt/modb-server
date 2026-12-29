package pt.adrianojlt.modb.playback.dto;

import java.util.List;

public record PlaybackSourcesResponse(
        String source,
        String sourceLabel,
        List<PlaybackSourceItem> sources) {
}

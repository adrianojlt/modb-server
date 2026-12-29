package pt.adrianojlt.modb.playback.service;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

public record PlaybackSettings(
        PlaybackSource source,
        SubtitleLanguage subtitles,
        SourceConfig config) {

    private static final String SOURCE_FIELD = "source";
    private static final String SUBTITLES_FIELD = "subtitles";
    private static final String BASE_URL_FIELD = "baseUrl";
    private static final String TV_PATH_FIELD = "tvPath";
    private static final String MOVIE_PATH_FIELD = "moviePath";
    private static final String SOURCE_CONFIGS_FIELD = "sourceConfigs";

    public static PlaybackSettings defaults() {
        return new PlaybackSettings(
                PlaybackSource.VIDSRC,
                SubtitleLanguage.PT_BR,
                PlaybackSource.VIDSRC.defaultConfig());
    }

    public static PlaybackSettings from(JsonNode payload) {
        return from(payload, null);
    }

    public static PlaybackSettings from(JsonNode payload, PlaybackSource requestedSource) {
        if (payload == null || !payload.isObject()) {
            PlaybackSource source = requestedSource == null ? PlaybackSource.VIDSRC : requestedSource;

            return new PlaybackSettings(source, SubtitleLanguage.PT_BR, source.defaultConfig());
        }

        PlaybackSource configuredSource = PlaybackSource.findByKey(payload.path(SOURCE_FIELD).textValue())
                .orElse(PlaybackSource.VIDSRC);
        PlaybackSource source = requestedSource == null ? configuredSource : requestedSource;
        SubtitleLanguage subtitles = SubtitleLanguage.findByKey(payload.path(SUBTITLES_FIELD).textValue())
                .orElse(SubtitleLanguage.PT_BR);
        Map<PlaybackSource, SourceConfig> configs = parseConfigs(payload.path(SOURCE_CONFIGS_FIELD));
        SourceConfig defaults = source.defaultConfig();
        SourceConfig candidate = configs.get(source);

        if (candidate == null) {
            return new PlaybackSettings(source, subtitles, defaults);
        }

        SourceConfig normalized = candidate.normalized(defaults);

        if (!normalized.isValid()) {
            normalized = defaults;
        }

        return new PlaybackSettings(source, subtitles, normalized);
    }

    private static Map<PlaybackSource, SourceConfig> parseConfigs(JsonNode node) {
        Map<PlaybackSource, SourceConfig> configs = new HashMap<>();

        if (!node.isObject()) {
            return configs;
        }

        Iterator<Map.Entry<String, JsonNode>> fields = node.fields();

        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            PlaybackSource source = PlaybackSource.findByKey(entry.getKey()).orElse(null);
            JsonNode configNode = entry.getValue();

            if (source == null || !configNode.isObject()) {
                continue;
            }

            String baseUrl = textOf(configNode, BASE_URL_FIELD).trim();
            String tvPath = textOf(configNode, TV_PATH_FIELD).trim();
            String moviePath = textOf(configNode, MOVIE_PATH_FIELD).trim();

            if (baseUrl.isEmpty() && moviePath.isEmpty() && tvPath.isEmpty()) {
                continue;
            }

            configs.put(source, new SourceConfig(baseUrl, moviePath, tvPath));
        }

        return configs;
    }

    private static String textOf(JsonNode node, String field) {
        String value = node.path(field).textValue();

        return value == null ? "" : value;
    }
}

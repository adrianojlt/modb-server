package pt.adrianojlt.modb.playback.service;

import java.util.Arrays;
import java.util.Optional;

public enum PlaybackSource {
    VIDSRC("vidsrc", "VidSrc", "https://vidsrc.sh", "/embed/movie", "/embed/tv"),
    VIDCORE("vidcore", "VidCore", "https://framextv.app", "/embed/movie", "/embed/tv"),
    VIDLINK("vidlink", "VidLink", "https://vidlink.pro", "/movie", "/tv"),
    VIDNEXT("vidnext", "VidNext", "https://vidnext.pro", "/movie", "/tv"),
    VIDFAST("vidfast", "VidFast", "https://vidfast.vc", "/movie", "/tv");

    private static final String VIDNEXT_ALIAS = "vidnest";

    private final String key;
    private final String label;
    private final String tvPath;
    private final String baseUrl;
    private final String moviePath;

    PlaybackSource(
            String key,
            String label,
            String baseUrl,
            String moviePath,
            String tvPath) {
        this.key = key;
        this.label = label;
        this.baseUrl = baseUrl;
        this.moviePath = moviePath;
        this.tvPath = tvPath;
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }

    public SourceConfig defaultConfig() {
        return new SourceConfig(baseUrl, moviePath, tvPath);
    }

    public boolean isVidSrc() {
        return this == VIDSRC;
    }

    public static Optional<PlaybackSource> findByKey(String key) {
        if (VIDNEXT_ALIAS.equals(key)) {
            return Optional.of(VIDNEXT);
        }

        return Arrays.stream(values())
                .filter(source -> source.key.equals(key))
                .findFirst();
    }
}

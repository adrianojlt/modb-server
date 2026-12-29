package pt.adrianojlt.modb.playback.service;

import java.net.URI;
import java.net.URISyntaxException;

public record SourceConfig(String baseUrl, String moviePath, String tvPath) {

    public SourceConfig normalized(SourceConfig defaults) {
        return new SourceConfig(
                normalizeBaseUrl(baseUrl, defaults.baseUrl),
                normalizePath(moviePath, defaults.moviePath),
                normalizePath(tvPath, defaults.tvPath));
    }

    public boolean isValid() {
        if (hasWhitespace(baseUrl) || hasWhitespace(moviePath) || hasWhitespace(tvPath)) {
            return false;
        }

        if (!moviePath.startsWith("/") || !tvPath.startsWith("/")) {
            return false;
        }

        try {
            URI uri = new URI(baseUrl);

            return "https".equals(uri.getScheme())
                    && uri.getHost() != null
                    && !uri.getHost().isBlank();
        } catch (URISyntaxException ex) {
            return false;
        }
    }

    public String movieUrl(String id) {
        return baseUrl + moviePath + "/" + id;
    }

    public String tvUrl(String id, int season, int episode) {
        return baseUrl + tvPath + "/" + id + "/" + season + "/" + episode;
    }

    private static String normalizeBaseUrl(String value, String fallback) {
        String trimmed = trimTrailingSlashes(value.trim());

        return trimmed.isEmpty() ? fallback : trimmed;
    }

    private static String normalizePath(String value, String fallback) {
        String trimmed = trimTrailingSlashes(value.trim());

        if (trimmed.isEmpty()) {
            return fallback;
        }

        return trimmed.startsWith("/") ? trimmed : "/" + trimmed;
    }

    private static String trimTrailingSlashes(String value) {
        int end = value.length();

        while (end > 0 && value.charAt(end - 1) == '/') {
            end--;
        }

        return value.substring(0, end);
    }

    private static boolean hasWhitespace(String value) {
        return value.chars().anyMatch(Character::isWhitespace);
    }
}

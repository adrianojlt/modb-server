package pt.adrianojlt.modb.titles.service;

import java.util.Arrays;
import java.util.Optional;

/** Kind of title, with its name in this API and the names TMDB uses for it and for its fields. */
public enum TitleType {
    MOVIE("movie", "movie", "title", "release_date"),
    SERIES("series", "tv", "name", "first_air_date");

    private final String value;
    private final String tmdbName;
    private final String tmdbTitleField;
    private final String tmdbDateField;

    TitleType(String value, String tmdbName, String tmdbTitleField, String tmdbDateField) {
        this.value = value;
        this.tmdbName = tmdbName;
        this.tmdbTitleField = tmdbTitleField;
        this.tmdbDateField = tmdbDateField;
    }

    public String value() {
        return value;
    }

    public String tmdbName() {
        return tmdbName;
    }

    public String tmdbTitleField() {
        return tmdbTitleField;
    }

    public String tmdbDateField() {
        return tmdbDateField;
    }

    public static Optional<TitleType> findByValue(String value) {
        return Arrays.stream(values())
                .filter(type -> type.value.equals(value))
                .findFirst();
    }

    public static Optional<TitleType> findByTmdbName(String tmdbName) {
        return Arrays.stream(values())
                .filter(type -> type.tmdbName.equals(tmdbName))
                .findFirst();
    }
}

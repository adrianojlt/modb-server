package pt.adrianojlt.modb.titles.service;

import java.util.Arrays;
import java.util.Optional;

/** Kind of search result, a title or a person, with its name in this API and its names in TMDB. */
public enum TitleType {
    MOVIE("movie", "movie", "title", "release_date", "poster_path"),
    SERIES("series", "tv", "name", "first_air_date", "poster_path"),
    PERSON("person", "person", "name", null, "profile_path");

    private final String value;
    private final String tmdbName;
    private final String tmdbTitleField;
    private final String tmdbDateField;
    private final String tmdbImageField;

    TitleType(
            String value,
            String tmdbName,
            String tmdbTitleField,
            String tmdbDateField,
            String tmdbImageField) {
        this.value = value;
        this.tmdbName = tmdbName;
        this.tmdbTitleField = tmdbTitleField;
        this.tmdbDateField = tmdbDateField;
        this.tmdbImageField = tmdbImageField;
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

    /** Empty for a person, who has no date. */
    public Optional<String> findTmdbDateField() {
        return Optional.ofNullable(tmdbDateField);
    }

    public String tmdbImageField() {
        return tmdbImageField;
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

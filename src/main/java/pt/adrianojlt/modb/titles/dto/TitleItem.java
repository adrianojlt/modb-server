package pt.adrianojlt.modb.titles.dto;

public record TitleItem(
        String tmdbId,
        String type,
        String title,
        String year,
        String poster,
        String department) {
}

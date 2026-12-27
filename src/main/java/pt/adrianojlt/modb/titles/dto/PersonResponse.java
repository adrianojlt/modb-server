package pt.adrianojlt.modb.titles.dto;

import java.util.List;

public record PersonResponse(
        String tmdbId,
        String name,
        String department,
        String photo,
        List<TitleItem> acting,
        List<TitleItem> directing) {
}

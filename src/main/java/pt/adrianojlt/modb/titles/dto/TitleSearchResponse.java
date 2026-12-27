package pt.adrianojlt.modb.titles.dto;

import java.util.List;

public record TitleSearchResponse(
        List<TitleItem> items,
        int page,
        int totalPages) {
}

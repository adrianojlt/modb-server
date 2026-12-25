package pt.adrianojlt.modb.admin.dto;

public record TvHealthItem(
        String target,
        String channelName,
        long ok,
        long error,
        long total,
        double successRate) {
}

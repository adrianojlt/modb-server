package pt.adrianojlt.modb.admin.dto;

public record VodHealthItem(
        String target,
        long ok,
        long error,
        long fallback,
        long total,
        double successRate) {
}

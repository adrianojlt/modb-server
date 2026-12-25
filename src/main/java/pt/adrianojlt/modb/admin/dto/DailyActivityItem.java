package pt.adrianojlt.modb.admin.dto;

public record DailyActivityItem(
        String date,
        long totalEvents,
        long errors,
        long activeInstalls) {
}

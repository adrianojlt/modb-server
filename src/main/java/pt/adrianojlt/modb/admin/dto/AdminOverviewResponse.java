package pt.adrianojlt.modb.admin.dto;

import java.util.List;

public record AdminOverviewResponse(
        int days,
        long activeInstalls24h,
        long activeInstallsPeriod,
        long totalUsers,
        long syncedUsers,
        long unconfirmedInstalls,
        DeviceBreakdownResponse deviceBreakdown,
        List<VersionBreakdownItem> versionBreakdown,
        List<VodHealthItem> vodHealth,
        List<TvHealthItem> tvHealth,
        List<DailyActivityItem> dailyActivity) {
}

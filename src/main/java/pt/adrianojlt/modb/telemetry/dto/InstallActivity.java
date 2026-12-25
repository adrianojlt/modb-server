package pt.adrianojlt.modb.telemetry.dto;

import java.time.Instant;

/** What one batch says about one install. A {@code null} field was not sent and leaves the stored value as it is. */
public record InstallActivity(
        String installId,
        String userName,
        String androidId,
        String deviceName,
        String manufacturer,
        String model,
        String appVersion,
        String deviceType,
        String lastIp,
        Long userId,
        String info,
        Instant seenAt) {

    /** Combines two events of the same batch: same install, IP, user and time. */
    public InstallActivity mergedWith(InstallActivity later) {
        return new InstallActivity(
                installId,
                latest(userName, later.userName),
                latest(androidId, later.androidId),
                latest(deviceName, later.deviceName),
                latest(manufacturer, later.manufacturer),
                latest(model, later.model),
                latest(appVersion, later.appVersion),
                latest(deviceType, later.deviceType),
                lastIp,
                userId,
                latest(info, later.info),
                seenAt);
    }

    private static String latest(String current, String later) {
        return later != null ? later : current;
    }
}

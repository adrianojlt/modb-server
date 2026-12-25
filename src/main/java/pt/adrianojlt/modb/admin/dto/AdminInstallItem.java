package pt.adrianojlt.modb.admin.dto;

import java.time.Instant;

import pt.adrianojlt.modb.telemetry.entity.Install;

public record AdminInstallItem(
        String installId,
        String displayName,
        String label,
        String userName,
        String manufacturer,
        String model,
        String deviceType,
        String appVersion,
        boolean confirmed,
        Instant firstSeenAt,
        Instant lastSeenAt,
        Long userId) {

    public static AdminInstallItem from(Install install) {
        return new AdminInstallItem(
                install.getInstallId(),
                install.displayName(),
                install.getLabel(),
                install.getUserName(),
                install.getManufacturer(),
                install.getModel(),
                install.getDeviceType(),
                install.getAppVersion(),
                install.isConfirmed(),
                install.getFirstSeenAt(),
                install.getLastSeenAt(),
                install.getUserId());
    }
}

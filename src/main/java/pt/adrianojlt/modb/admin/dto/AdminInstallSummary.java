package pt.adrianojlt.modb.admin.dto;

import java.time.Instant;

import pt.adrianojlt.modb.telemetry.entity.Install;

public record AdminInstallSummary(
        String installId,
        String displayName,
        String deviceType,
        boolean confirmed,
        Instant lastSeenAt) {

    public static AdminInstallSummary from(Install install) {
        return new AdminInstallSummary(
                install.getInstallId(),
                install.displayName(),
                install.getDeviceType(),
                install.isConfirmed(),
                install.getLastSeenAt());
    }
}

package pt.adrianojlt.modb.auth.dto;

public record DeviceApproveResponse(
        String status,
        String deviceType,
        String deviceName) {
}

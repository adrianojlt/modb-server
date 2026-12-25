package pt.adrianojlt.modb.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import pt.adrianojlt.modb.auth.entity.DeviceCodeStatus;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record DevicePollResponse(
        String status,
        String accessToken,
        String refreshToken,
        UserResponse user) {

    public static DevicePollResponse pending() {
        return new DevicePollResponse(DeviceCodeStatus.PENDING.apiValue(), null, null, null);
    }

    public static DevicePollResponse expired() {
        return new DevicePollResponse(DeviceCodeStatus.EXPIRED.apiValue(), null, null, null);
    }

    public static DevicePollResponse approved(AuthResponse authResponse) {
        return new DevicePollResponse(
                DeviceCodeStatus.APPROVED.apiValue(),
                authResponse.accessToken(),
                authResponse.refreshToken(),
                authResponse.user());
    }
}

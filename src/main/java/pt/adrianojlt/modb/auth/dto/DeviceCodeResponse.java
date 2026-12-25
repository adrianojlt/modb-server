package pt.adrianojlt.modb.auth.dto;

public record DeviceCodeResponse(
        String deviceCode,
        String userCode,
        String verificationUrl,
        long expiresIn,
        int intervalSeconds) {
}

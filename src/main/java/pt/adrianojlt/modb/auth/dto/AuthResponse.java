package pt.adrianojlt.modb.auth.dto;

public record AuthResponse(
        String accessToken,
        String refreshToken,
        UserResponse user) {
}

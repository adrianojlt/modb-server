package pt.adrianojlt.modb.admin.dto;

import java.time.Instant;

import pt.adrianojlt.modb.auth.entity.AuthSession;

public record AdminSessionItem(
        Long id,
        String deviceType,
        String deviceName,
        Instant createdAt,
        Instant lastUsedAt,
        Instant expiresAt) {

    public static AdminSessionItem from(AuthSession session) {
        return new AdminSessionItem(
                session.getId(),
                session.getDeviceType(),
                session.getDeviceName(),
                session.getCreatedAt(),
                session.getLastUsedAt(),
                session.getExpiresAt());
    }
}

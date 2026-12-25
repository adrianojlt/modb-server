package pt.adrianojlt.modb.auth.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = DeviceCode.TABLE_NAME)
public class DeviceCode {

    public static final String TABLE_NAME = "device_codes";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_code", nullable = false, unique = true, length = 16)
    private String userCode;

    @Column(name = "device_code_hash", nullable = false, unique = true, length = 128)
    private String deviceCodeHash;

    @Column(name = "device_type", length = 32)
    private String deviceType;

    @Column(name = "device_name", length = 120)
    private String deviceName;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private DeviceCodeStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected DeviceCode() {
    }

    public DeviceCode(
            String userCode,
            String deviceCodeHash,
            String deviceType,
            String deviceName,
            Instant createdAt,
            Instant expiresAt) {
        this.userCode = userCode;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.deviceType = deviceType;
        this.deviceName = deviceName;
        this.deviceCodeHash = deviceCodeHash;
        this.status = DeviceCodeStatus.PENDING;
    }

    public Long getId() {
        return id;
    }

    public String getUserCode() {
        return userCode;
    }

    public String getDeviceCodeHash() {
        return deviceCodeHash;
    }

    public String getDeviceType() {
        return deviceType;
    }

    public String getDeviceName() {
        return deviceName;
    }

    public DeviceCodeStatus getStatus() {
        return status;
    }

    public User getUser() {
        return user;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public boolean isExpired(Instant now) {
        return !expiresAt.isAfter(now);
    }

    public void approve(User approvingUser) {
        this.user = approvingUser;
        this.status = DeviceCodeStatus.APPROVED;
    }

    public void markConsumed() {
        this.status = DeviceCodeStatus.CONSUMED;
    }

    public void markExpired() {
        this.status = DeviceCodeStatus.EXPIRED;
    }
}

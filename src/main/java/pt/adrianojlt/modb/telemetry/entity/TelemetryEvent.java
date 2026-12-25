package pt.adrianojlt.modb.telemetry.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = TelemetryEvent.TABLE_NAME)
public class TelemetryEvent {

    public static final String TABLE_NAME = "telemetry_events";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(name = "outcome", nullable = false, length = 32)
    private String outcome;

    @Column(name = "target", length = 255)
    private String target;

    @Column(name = "app_version", length = 64)
    private String appVersion;

    @Column(name = "device_type", length = 32)
    private String deviceType;

    @Column(name = "install_id", nullable = false, length = 64)
    private String installId;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "meta", columnDefinition = "LONGTEXT")
    private String meta;

    protected TelemetryEvent() {
    }

    public TelemetryEvent(
            Instant createdAt,
            String eventType,
            String outcome,
            String target,
            String appVersion,
            String deviceType,
            String installId,
            Long userId,
            String meta) {
        this.meta = meta;
        this.target = target;
        this.userId = userId;
        this.outcome = outcome;
        this.createdAt = createdAt;
        this.eventType = eventType;
        this.installId = installId;
        this.appVersion = appVersion;
        this.deviceType = deviceType;
    }

    public Long getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getEventType() {
        return eventType;
    }

    public String getOutcome() {
        return outcome;
    }

    public String getTarget() {
        return target;
    }

    public String getAppVersion() {
        return appVersion;
    }

    public String getDeviceType() {
        return deviceType;
    }

    public String getInstallId() {
        return installId;
    }

    public Long getUserId() {
        return userId;
    }

    public String getMeta() {
        return meta;
    }
}

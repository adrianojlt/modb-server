package pt.adrianojlt.modb.telemetry.entity;

import java.time.Instant;
import java.util.stream.Stream;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One app install. Rows are created and refreshed only by {@code InstallRepository#recordActivity}. */
@Entity
@Table(name = Install.TABLE_NAME)
public class Install {

    public static final String TABLE_NAME = "installs";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "install_id", nullable = false, unique = true, length = 64)
    private String installId;

    @Column(name = "label", length = 120)
    private String label;

    @Column(name = "user_name", length = 60)
    private String userName;

    @Column(name = "android_id", length = 120)
    private String androidId;

    @Column(name = "device_name", length = 120)
    private String deviceName;

    @Column(name = "manufacturer", length = 120)
    private String manufacturer;

    @Column(name = "model", length = 120)
    private String model;

    @Column(name = "app_version", length = 64)
    private String appVersion;

    @Column(name = "device_type", length = 32)
    private String deviceType;

    @Column(name = "last_ip", length = 45)
    private String lastIp;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "info", columnDefinition = "LONGTEXT")
    private String info;

    @Column(name = "first_seen_at", nullable = false)
    private Instant firstSeenAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    protected Install() {
    }

    public String getInstallId() {
        return installId;
    }

    public String getLabel() {
        return label;
    }

    public String getUserName() {
        return userName;
    }

    public String getAndroidId() {
        return androidId;
    }

    public String getDeviceName() {
        return deviceName;
    }

    public String getManufacturer() {
        return manufacturer;
    }

    public String getModel() {
        return model;
    }

    public String getAppVersion() {
        return appVersion;
    }

    public String getDeviceType() {
        return deviceType;
    }

    public String getLastIp() {
        return lastIp;
    }

    public Long getUserId() {
        return userId;
    }

    public String getInfo() {
        return info;
    }

    public Instant getFirstSeenAt() {
        return firstSeenAt;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public boolean isConfirmed() {
        return confirmedAt != null;
    }

    public String displayName() {
        return Stream.of(label, userName, deviceName, model)
                .filter(name -> name != null && !name.isBlank())
                .findFirst()
                .orElse(null);
    }

    public void updateLabel(String newLabel) {
        this.label = newLabel == null || newLabel.isBlank() ? null : newLabel.trim();
    }

    public void confirm(Instant now) {
        if (confirmedAt == null) {
            this.confirmedAt = now;
        }
    }

    public void unconfirm() {
        this.confirmedAt = null;
    }
}

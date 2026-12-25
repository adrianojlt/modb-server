CREATE TABLE users (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    email         VARCHAR(255) NOT NULL,
    google_sub    VARCHAR(255) NULL,
    password_hash VARCHAR(255) NULL,
    display_name  VARCHAR(120) NULL,
    role          VARCHAR(32)  NOT NULL DEFAULT 'USER',
    created_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    last_seen_at  DATETIME(6)  NULL,

    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT uk_users_google_sub UNIQUE (google_sub)
);

CREATE TABLE auth_sessions (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    user_id            BIGINT       NOT NULL,
    refresh_token_hash VARCHAR(128) NOT NULL,
    device_type        VARCHAR(32)  NULL,
    device_name        VARCHAR(120) NULL,
    created_at         DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    last_used_at       DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    expires_at         DATETIME(6)  NOT NULL,
    revoked_at         DATETIME(6)  NULL,

    CONSTRAINT pk_auth_sessions PRIMARY KEY (id),
    CONSTRAINT uk_auth_sessions_refresh_token_hash UNIQUE (refresh_token_hash),
    CONSTRAINT fk_auth_sessions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_auth_sessions_user_id ON auth_sessions (user_id);

CREATE TABLE device_codes (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    user_code        VARCHAR(16)  NOT NULL,
    device_code_hash VARCHAR(128) NOT NULL,
    device_type      VARCHAR(32)  NULL,
    device_name      VARCHAR(120) NULL,
    status           VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    user_id          BIGINT       NULL,
    created_at       DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    expires_at       DATETIME(6)  NOT NULL,

    CONSTRAINT pk_device_codes PRIMARY KEY (id),
    CONSTRAINT uk_device_codes_user_code UNIQUE (user_code),
    CONSTRAINT uk_device_codes_device_code_hash UNIQUE (device_code_hash),
    CONSTRAINT fk_device_codes_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_device_codes_status CHECK (status IN ('PENDING', 'APPROVED', 'CONSUMED', 'EXPIRED'))
);

CREATE INDEX idx_device_codes_expires_at ON device_codes (expires_at);

CREATE TABLE user_sync (
    user_id    BIGINT      NOT NULL,
    section    VARCHAR(64) NOT NULL,
    payload    LONGTEXT    NOT NULL,
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),

    CONSTRAINT pk_user_sync PRIMARY KEY (user_id, section),
    CONSTRAINT fk_user_sync_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE telemetry_events (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    event_type  VARCHAR(64)  NOT NULL,
    outcome     VARCHAR(32)  NOT NULL,
    target      VARCHAR(255) NULL,
    app_version VARCHAR(64)  NULL,
    device_type VARCHAR(32)  NULL,
    install_id  VARCHAR(64)  NOT NULL,
    user_id     BIGINT       NULL,
    meta        LONGTEXT     NULL,

    CONSTRAINT pk_telemetry_events PRIMARY KEY (id),
    CONSTRAINT fk_telemetry_events_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL
);

CREATE INDEX idx_telemetry_events_created_at ON telemetry_events (created_at);
CREATE INDEX idx_telemetry_events_event_type_created_at ON telemetry_events (event_type, created_at);
CREATE INDEX idx_telemetry_events_target_created_at ON telemetry_events (target, created_at);
CREATE INDEX idx_telemetry_events_install_id ON telemetry_events (install_id);

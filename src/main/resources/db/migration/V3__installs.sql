-- install_id is compared byte by byte, as the application does: "Ab" and "ab" are two installs.
CREATE TABLE installs (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    install_id    VARCHAR(64)  COLLATE utf8mb4_bin NOT NULL,
    label         VARCHAR(120) NULL,
    user_name     VARCHAR(60)  NULL,
    android_id    VARCHAR(120) NULL,
    device_name   VARCHAR(120) NULL,
    manufacturer  VARCHAR(120) NULL,
    model         VARCHAR(120) NULL,
    app_version   VARCHAR(64)  NULL,
    device_type   VARCHAR(32)  NULL,
    last_ip       VARCHAR(45)  NULL,
    user_id       BIGINT       NULL,
    info          LONGTEXT     NULL,
    first_seen_at DATETIME(6)  NOT NULL,
    last_seen_at  DATETIME(6)  NOT NULL,
    confirmed_at  DATETIME(6)  NULL,

    CONSTRAINT pk_installs PRIMARY KEY (id),
    CONSTRAINT uk_installs_install_id UNIQUE (install_id),
    CONSTRAINT fk_installs_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL
);

CREATE INDEX idx_installs_user_id ON installs (user_id);
CREATE INDEX idx_installs_android_id ON installs (android_id);
CREATE INDEX idx_installs_confirmed_at_last_seen_at ON installs (confirmed_at, last_seen_at);

-- The events of one batch share created_at, so the id decides which one is the latest.
-- Ids that the API no longer accepts are left out: they can neither be opened by URL nor send events again.
INSERT INTO installs (install_id, app_version, device_type, user_id, first_seen_at, last_seen_at)
SELECT install_id, app_version, device_type, user_id, first_seen_at, last_seen_at
FROM (
    SELECT install_id,
           app_version,
           device_type,
           user_id,
           MIN(created_at) OVER (PARTITION BY install_id) AS first_seen_at,
           MAX(created_at) OVER (PARTITION BY install_id) AS last_seen_at,
           ROW_NUMBER() OVER (PARTITION BY install_id ORDER BY created_at DESC, id DESC) AS row_num
    FROM telemetry_events
    WHERE install_id <> ''
      AND install_id NOT REGEXP '[^A-Za-z0-9._-]'
) ranked_events
WHERE row_num = 1;

-- Fictitious data for testing the backoffice locally. Never run it in production: it creates an admin
-- with a known password. Run it after the backend has created the tables.
-- Running it again replaces only its own rows: the 4 users below and the installs named "seed-...".
--
-- Users (password "modb1234"): admin@example.com, ana@example.com, rui@example.com, eva@example.com

SET NAMES utf8mb4;

DELIMITER //
IF DATABASE() <> 'modb_dev' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'dev/seed.sql only runs on the modb_dev database';
END IF//
DELIMITER ;

SET @now = UTC_TIMESTAMP(6);
SET @password_hash = '$2a$10$1gkTNlHVHa890q27MYprNeOZD7/Fuv8qU75jru9f5x30ojyXhtzAq';

START TRANSACTION;

DELETE FROM telemetry_events WHERE install_id LIKE 'seed-%';
DELETE FROM installs WHERE install_id LIKE 'seed-%';
DELETE FROM users
WHERE email IN ('admin@example.com', 'ana@example.com', 'rui@example.com', 'eva@example.com');

INSERT INTO users (email, password_hash, display_name, role, created_at, last_seen_at) VALUES
    ('admin@example.com', @password_hash, 'Admin Dev',  'ADMIN', @now - INTERVAL 60 DAY, @now),
    ('ana@example.com',   @password_hash, 'Ana Teste',  'USER',  @now - INTERVAL 40 DAY, @now - INTERVAL 2 HOUR),
    ('rui@example.com',   @password_hash, 'Rui Teste',  'USER',  @now - INTERVAL 20 DAY, @now - INTERVAL 1 DAY),
    ('eva@example.com',   @password_hash, 'Eva Teste',  'USER',  @now - INTERVAL 5 DAY,  NULL);

-- seed-tv-sala and seed-tv-sala-old are the same device: they share the Android ID.
-- seed-tv-legacy comes from an app version that did not send the device info.
INSERT INTO installs (
    install_id, label, user_name, android_id, device_name, manufacturer, model,
    app_version, device_type, last_ip, user_id, first_seen_at, last_seen_at, confirmed_at
)
SELECT s.install_id, s.label, s.user_name, s.android_id, s.device_name, s.manufacturer, s.model,
       s.app_version, s.device_type, s.last_ip, u.id,
       @now - INTERVAL s.first_day DAY,
       @now - INTERVAL s.last_day DAY,
       IF(s.confirmed, @now - INTERVAL s.last_day DAY, NULL)
FROM (
    SELECT 'seed-tv-sala' AS install_id, 'TV da sala' AS label, 'Ana' AS user_name,
           'seed00000000000a' AS android_id, 'Sala' AS device_name, 'Xiaomi' AS manufacturer,
           'Mi Box S' AS model, '1.158' AS app_version, 'tv' AS device_type, '203.0.113.10' AS last_ip,
           'ana@example.com' AS email, 12 AS first_day, 0 AS last_day, TRUE AS confirmed
    UNION ALL SELECT 'seed-tv-sala-old', NULL, 'Ana', 'seed00000000000a', 'Sala', 'Xiaomi',
           'Mi Box S', '1.140', 'tv', '203.0.113.10', 'ana@example.com', 30, 13, TRUE
    UNION ALL SELECT 'seed-phone-ana', NULL, 'Ana', 'seed00000000000b', 'Telemóvel da Ana', 'Samsung',
           'SM-S911B', '1.158', 'phone', '203.0.113.10', 'ana@example.com', 28, 0, TRUE
    UNION ALL SELECT 'seed-phone-rui', 'Rui (trabalho)', 'Rui', 'seed00000000000c', 'Pixel 8', 'Google',
           'Pixel 8', '1.152', 'phone', '203.0.113.20', 'rui@example.com', 20, 1, TRUE
    UNION ALL SELECT 'seed-tv-quarto', NULL, NULL, 'seed00000000000d', 'Quarto', 'TCL',
           'Smart TV Pro', '1.158', 'tv', '203.0.113.30', NULL, 25, 0, TRUE
    UNION ALL SELECT 'seed-tv-anon', NULL, NULL, 'seed00000000000e', NULL, 'Amlogic',
           'X96 Max', '1.152', 'tv', '203.0.113.40', NULL, 15, 0, FALSE
    UNION ALL SELECT 'seed-phone-anon', NULL, NULL, 'seed00000000000f', NULL, 'Motorola',
           'moto g54', '1.158', 'phone', '203.0.113.50', NULL, 6, 0, FALSE
    UNION ALL SELECT 'seed-phone-new', NULL, 'Eva', 'seed000000000010', 'Telemóvel da Eva', 'Xiaomi',
           'Redmi Note 13', '1.158', 'phone', '203.0.113.60', 'eva@example.com', 2, 0, FALSE
    UNION ALL SELECT 'seed-tv-legacy', NULL, NULL, NULL, NULL, NULL,
           NULL, '1.120', 'tv', '203.0.113.70', NULL, 30, 8, FALSE
    UNION ALL SELECT 'seed-unknown', NULL, NULL, NULL, NULL, 'Generic',
           'AOSP', '1.140', 'unknown', '203.0.113.80', NULL, 18, 10, FALSE
) s
LEFT JOIN users u ON u.email = s.email;

UPDATE installs
SET info = JSON_OBJECT(
        'userName', user_name,
        'androidId', android_id,
        'deviceName', device_name,
        'manufacturer', manufacturer,
        'brand', manufacturer,
        'model', model,
        'androidVersion', IF(device_type = 'tv', '11', '14'),
        'abi', IF(device_type = 'tv', 'armeabi-v7a', 'arm64-v8a'),
        'ramMb', IF(device_type = 'tv', 2048, 8192),
        'storageTotalMb', IF(device_type = 'tv', 8192, 131072),
        'storageFreeMb', IF(device_type = 'tv', 3100, 54000),
        'screenWidthPx', IF(device_type = 'tv', 1920, 1080),
        'screenHeightPx', IF(device_type = 'tv', 1080, 2340),
        'batteryPercent', IF(device_type = 'phone', 76, NULL),
        'networkType', IF(device_type = 'tv', 'ethernet', 'wifi'),
        'vpnActive', FALSE,
        'locale', 'pt-PT',
        'timeZone', 'Europe/Lisbon')
WHERE install_id LIKE 'seed-%'
  AND model IS NOT NULL;

-- Up to 5 events per install and day: slot 0 is the app opening, the others are playbacks.
-- Each pick comes from a hash of the install, day and slot, so every run gives the same mix.
INSERT INTO telemetry_events (
    created_at, event_type, outcome, target, app_version, device_type, install_id, user_id, meta
)
SELECT p.created_at,
       CASE
           WHEN p.slot = 0 THEN 'app_open'
           WHEN p.is_tv THEN IF(p.failed, 'tv_play_error', 'tv_play_ok')
           ELSE IF(p.failed, 'vod_play_error', 'vod_play_ok')
       END,
       CASE WHEN p.slot = 0 THEN 'info' WHEN p.failed THEN 'error' ELSE 'ok' END,
       CASE
           WHEN p.slot = 0 THEN 'app'
           WHEN p.is_tv THEN CONCAT('channel:', 900 + p.pick)
           ELSE ELT(p.pick, 'vidsrc', 'vidcore', 'vidlink', 'vidnext', 'vidfast')
       END,
       p.app_version, p.device_type, p.install_id, p.user_id,
       CASE
           WHEN p.slot = 0 THEN
               JSON_OBJECT('sdkInt', 34, 'isDebug', FALSE, 'install', JSON_QUERY(p.info, '$'))
           WHEN p.is_tv AND p.failed THEN
               JSON_OBJECT('channelName', CONCAT('Canal Teste ', p.pick), 'player', 'media3',
                           'stage', 'PLAYBACK', 'reason', 'HTTP 403')
           WHEN p.is_tv THEN
               JSON_OBJECT('channelName', CONCAT('Canal Teste ', p.pick), 'player', 'media3',
                           'startupMs', 800 + p.chance * 25)
           WHEN p.failed THEN
               JSON_OBJECT('imdbId', 'tt0000001', 'mediaType', 'movie',
                           'reason', 'timeout', 'fallbackTriggered', TRUE)
           ELSE JSON_OBJECT('imdbId', 'tt0000001', 'mediaType', 'movie')
       END
FROM (
    SELECT r.*,
           r.device_type = 'tv' AND r.kind < 70 AS is_tv,
           -- Success rates that show the three health levels: good, warning and critical.
           r.chance < ELT(r.pick, 5, 8, 12, 25, 45) AS failed
    FROM (
        SELECT h.*,
               @now - INTERVAL (h.day * 1440 + CONV(SUBSTR(h.hash, 1, 4), 16, 10) % 600) MINUTE AS created_at,
               1 + CONV(SUBSTR(h.hash, 5, 4), 16, 10) % 5 AS pick,
               CONV(SUBSTR(h.hash, 9, 4), 16, 10) % 100 AS chance,
               CONV(SUBSTR(h.hash, 13, 4), 16, 10) % 100 AS kind,
               CONV(SUBSTR(h.hash, 17, 4), 16, 10) % 100 AS presence
        FROM (
            SELECT i.install_id, i.app_version, i.device_type, i.user_id, i.info, i.first_seen_at, i.last_seen_at,
                   days.seq AS day,
                   slots.seq AS slot,
                   MD5(CONCAT_WS('/', i.install_id, days.seq, slots.seq)) AS hash
            FROM installs i
            JOIN seq_0_to_30 days
            JOIN seq_0_to_4 slots
            WHERE i.install_id LIKE 'seed-%'
        ) h
    ) r
    WHERE r.presence < 70
      AND r.created_at BETWEEN r.first_seen_at AND r.last_seen_at
) p
ORDER BY p.created_at;

-- The app itself always sets these from the events.
UPDATE installs i
JOIN (
    SELECT install_id, MIN(created_at) AS first_event_at, MAX(created_at) AS last_event_at
    FROM telemetry_events
    WHERE install_id LIKE 'seed-%'
    GROUP BY install_id
) e ON e.install_id = i.install_id
SET i.first_seen_at = e.first_event_at,
    i.last_seen_at = e.last_event_at;

COMMIT;

SELECT (SELECT COUNT(*) FROM users WHERE email LIKE '%@example.com') AS users,
       (SELECT COUNT(*) FROM installs WHERE install_id LIKE 'seed-%') AS installs,
       (SELECT COUNT(*) FROM telemetry_events WHERE install_id LIKE 'seed-%') AS events;

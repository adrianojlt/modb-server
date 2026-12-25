CREATE TABLE auth_exchange_codes (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    code_hash   VARCHAR(128) NOT NULL,
    user_id     BIGINT       NOT NULL,
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    expires_at  DATETIME(6)  NOT NULL,
    consumed_at DATETIME(6)  NULL,

    CONSTRAINT pk_auth_exchange_codes PRIMARY KEY (id),
    CONSTRAINT uk_auth_exchange_codes_code_hash UNIQUE (code_hash),
    CONSTRAINT fk_auth_exchange_codes_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_auth_exchange_codes_expires_at ON auth_exchange_codes (expires_at);

CREATE TABLE recommendations (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    user_id         BIGINT       NOT NULL,
    recommended_by  BIGINT       NULL,
    title_id        VARCHAR(12)  NOT NULL,
    title           VARCHAR(300) NOT NULL,
    title_year      VARCHAR(20)  NOT NULL,
    title_type      VARCHAR(16)  NOT NULL,
    poster          VARCHAR(500) NULL,
    message         VARCHAR(200) NULL,
    previous_status VARCHAR(16)  NOT NULL,
    recommended_at  DATETIME(6)  NOT NULL,
    dismissed_at    DATETIME(6)  NULL,

    CONSTRAINT pk_recommendations PRIMARY KEY (id),
    CONSTRAINT uk_recommendations_user_id_title_id UNIQUE (user_id, title_id),
    CONSTRAINT fk_recommendations_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_recommendations_recommended_by FOREIGN KEY (recommended_by) REFERENCES users (id) ON DELETE SET NULL
);

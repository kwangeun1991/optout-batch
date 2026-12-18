CREATE TABLE IF NOT EXISTS opt_out (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    phone_number VARCHAR(20) NOT NULL,
    service_code VARCHAR(20) NOT NULL,
    requested_at TIMESTAMP   NOT NULL,
    source_date  DATE        NOT NULL,
    updated_at   TIMESTAMP   NOT NULL,
    CONSTRAINT uk_opt_out_phone_service UNIQUE (phone_number, service_code)
);

CREATE TABLE IF NOT EXISTS member_account (
    member_id       BIGINT       PRIMARY KEY,
    name            VARCHAR(50),
    phone_number    VARCHAR(20),
    address         VARCHAR(200),
    last_active_at  TIMESTAMP    NOT NULL,
    deidentified_at TIMESTAMP    NULL,
    INDEX ix_member_account_last_active (last_active_at)
);

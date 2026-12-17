CREATE TABLE IF NOT EXISTS security_token (
    digest VARCHAR(64) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    purpose VARCHAR(16) NOT NULL,
    version_hash VARCHAR(64) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    INDEX idx_security_expiry (expires_at)
);
CREATE TABLE IF NOT EXISTS security_attempt (
    bucket VARCHAR(128) PRIMARY KEY,
    attempts INT NOT NULL,
    expires_at BIGINT NOT NULL,
    INDEX idx_attempt_expiry (expires_at)
);

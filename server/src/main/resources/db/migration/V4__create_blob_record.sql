CREATE TABLE blob_record (
    blob_id VARCHAR(64) PRIMARY KEY,
    size_bytes BIGINT NOT NULL CHECK (size_bytes BETWEEN 0 AND 26214400),
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_blob_record_expiry ON blob_record (expires_at);

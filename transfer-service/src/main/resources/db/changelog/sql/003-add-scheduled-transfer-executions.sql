
--liquibase formatted sql

--changeset denis:003-add-scheduled-transfer-executions

CREATE TABLE scheduled_transfer_executions (
    execution_key VARCHAR(255) PRIMARY KEY,
    transfer_id UUID NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PROCESSING',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_scheduled_transfer_status
        CHECK (status IN ('PROCESSING', 'COMPLETED', 'FAILED')),

    CONSTRAINT fk_scheduled_transfer_transfer
        FOREIGN KEY (transfer_id)
            REFERENCES transfers(id)
);

CREATE INDEX idx_scheduled_transfer_executions_transfer_id
    ON scheduled_transfer_executions (transfer_id);

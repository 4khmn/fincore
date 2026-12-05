
--liquibase formatted sql

--changeset denis:002-add-operations

CREATE TABLE operations (
                            id UUID PRIMARY KEY,
                            sender_account_id UUID NULL,
                            receiver_account_id UUID NULL,
                            operation_type VARCHAR(30) NOT NULL,
                            status VARCHAR(20) NOT NULL,
                            amount_minor BIGINT NOT NULL,
                            currency VARCHAR(3) NOT NULL,
                            reference_id UUID NOT NULL,
                            external_event_id VARCHAR(255) NULL UNIQUE,
                            created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_operations_sender_created_at
    ON operations (sender_account_id, created_at DESC);

CREATE INDEX idx_operations_receiver_created_at
    ON operations (receiver_account_id, created_at DESC);

CREATE INDEX idx_operations_created_at
    ON operations (created_at DESC);
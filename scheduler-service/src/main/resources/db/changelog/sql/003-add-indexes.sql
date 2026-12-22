--liquibase formatted sql

--changeset scheduler:003-add-indexes

CREATE INDEX idx_outbox_events_unpublished
    ON outbox_events (created_at)
    WHERE published_at IS NULL;

CREATE INDEX idx_scheduled_operations_owner_created
    ON scheduled_operations (owner_user_id, created_at DESC);

CREATE INDEX idx_scheduled_executions_operation_scheduled
    ON scheduled_executions (scheduled_operation_id, scheduled_for DESC);

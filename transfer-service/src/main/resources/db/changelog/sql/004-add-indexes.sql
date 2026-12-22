--liquibase formatted sql

--changeset denis:004-add-indexes

CREATE INDEX idx_transfer_status_history_transfer_changed
    ON transfer_status_history (transfer_id, changed_at);

CREATE INDEX idx_operations_reference_id
    ON operations (reference_id);

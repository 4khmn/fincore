DELETE FROM transfer_status_history;
DELETE FROM idempotency_records;
DELETE FROM scheduled_transfer_executions;
DELETE FROM operations;
DELETE FROM transfers;


INSERT INTO operations (id, sender_account_id, receiver_account_id, operation_type, status, amount_minor, currency, reference_id, created_at)
VALUES (
    '123e4567-e89b-12d3-a456-426614175000',
    '123e4567-e89b-12d3-a456-426614174111',
    '123e4567-e89b-12d3-a456-426614174222',
    'TRANSFER',
    'COMPLETED',
    10000,
    'RUB',
    '123e4567-e89b-12d3-a456-426614174000',
    CURRENT_TIMESTAMP
);

INSERT INTO transfers (id, sender_user_id, receiver_user_id, from_account_id, to_account_id, amount_minor, currency, status, description, created_at, updated_at)
VALUES (
    '123e4567-e89b-12d3-a456-426614174000',
    '123e4567-e89b-12d3-a456-426614174999',
    '123e4567-e89b-12d3-a456-426614174888',
    '123e4567-e89b-12d3-a456-426614174111',
    '123e4567-e89b-12d3-a456-426614174222',
    10000,
    'RUB',
    'COMPLETED',
    'Integration test transfer',
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
);

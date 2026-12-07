--liquibase formatted sql

--changeset denis_akhmin:init-test-accounts
INSERT INTO accounts (id, owner_user_id, account_type, currency, status, created_at)
VALUES (
    '123e4567-e89b-12d3-a456-426614174000',
    '123e4567-e89b-12d3-a456-426614174999',
    'USER',
    'RUB',
    'ACTIVE',
    CURRENT_TIMESTAMP
);

INSERT INTO account_balances (account_id, balance_minor, updated_at)
VALUES (
    '123e4567-e89b-12d3-a456-426614174000',
    10000,
    CURRENT_TIMESTAMP
);

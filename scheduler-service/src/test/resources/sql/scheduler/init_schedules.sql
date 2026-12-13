DELETE FROM scheduled_operations;

INSERT INTO scheduled_operations (
    id, owner_user_id, from_account_id, to_account_id,
    amount_minor, currency, schedule_type, execute_at,
    cron_expression, time_zone, status, next_execution_at,
    created_at, updated_at
) VALUES (
    '11111111-1111-1111-1111-111111111111',
    '22222222-2222-2222-2222-222222222222',
    '33333333-3333-3333-3333-333333333333',
    '44444444-4444-4444-4444-444444444444',
    10000,
    'RUB',
    'ONCE',
    '2026-12-14 12:00:00+03',
    NULL,
    'UTC',
    'ACTIVE',
    '2026-12-14 12:00:00+03',
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
);

INSERT INTO scheduled_operations (
    id, owner_user_id, from_account_id, to_account_id,
    amount_minor, currency, schedule_type, execute_at,
    cron_expression, time_zone, status, next_execution_at,
    created_at, updated_at
) VALUES (
    '22222222-2222-2222-2222-222222222222',
    '22222222-2222-2222-2222-222222222222',
    '33333333-3333-3333-3333-333333333333',
    '44444444-4444-4444-4444-444444444444',
    10000,
    'RUB',
    'RECURRING',
    NULL,
    '0 0 12 * * ?',
    'Europe/Moscow',
    'ACTIVE',
    '2026-12-14 12:00:00+03',
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
);

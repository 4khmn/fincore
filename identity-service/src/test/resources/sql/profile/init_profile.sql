INSERT INTO users (id, username, password_hash, role, created_at)
VALUES (
    '123e4567-e89b-12d3-a456-426614174001',
    'ivan',
    'hashed-password',
    'USER',
    TIMESTAMP '2026-12-23 10:00:00'
);

INSERT INTO profiles (id, user_id, first_name, last_name, bio, email, phone_number, avatar_url)
VALUES (
    '123e4567-e89b-12d3-a456-426614174002',
    '123e4567-e89b-12d3-a456-426614174001',
    'Ivan',
    'Petrov',
    'initial bio',
    'ivan@example.com',
    '+79991234567',
    'http://localhost:8081/api/v1/avatars/ivan_old.png'
);

# Transfer Service — ERD

## 1. TRANSFERS

Основная таблица переводов.

| Поле | Тип | Ограничения | Описание |
|---|---|---|---|
| id | UUID | PK | Идентификатор перевода |
| sender_user_id | UUID | NOT NULL | Пользователь-отправитель |
| receiver_user_id | UUID | NOT NULL | Пользователь-получатель |
| from_account_id | UUID | NOT NULL | Счёт списания |
| to_account_id | UUID | NOT NULL | Счёт зачисления |
| amount_minor | BIGINT | NOT NULL | Сумма в минимальных единицах |
| currency | VARCHAR(3) | NOT NULL | Валюта |
| status | VARCHAR(20) | NOT NULL | Статус перевода |
| description | VARCHAR(500) | NULL | Описание |
| created_at | TIMESTAMPTZ | NOT NULL | Дата создания |
| updated_at | TIMESTAMPTZ | NOT NULL | Дата обновления |

## 2. OPERATIONS

Таблица истории всех финансовых операций пользователя (переводы и пополнения).

| Поле | Тип | Ограничения | Описание |
|---|---|---|---|
| id | UUID | PK | Идентификатор записи операции |
| sender_account_id | UUID | NULL | Счёт отправителя (null при пополнении) |
| receiver_account_id | UUID | NULL | Счёт получателя |
| operation_type | VARCHAR(30) | NOT NULL | TRANSFER или TOP_UP |
| status | VARCHAR(20) | NOT NULL | Статус операции |
| amount_minor | BIGINT | NOT NULL | Сумма в минимальных единицах |
| currency | VARCHAR(3) | NOT NULL | Валюта |
| reference_id | UUID | NOT NULL | ID связанного перевода или транзакции Ledger |
| created_at | TIMESTAMPTZ | NOT NULL | Дата создания |

## 3. IDEMPOTENCY_RECORDS

Хранит результаты обработки запросов с idempotency key.

| Поле | Тип | Ограничения | Описание |
|---|---|---|---|
| id | UUID | PK | Идентификатор записи |
| user_id | UUID | NOT NULL | Пользователь |
| idempotency_key | UUID | NOT NULL | Ключ запроса |
| request_hash | VARCHAR(64) | NOT NULL | Хеш параметров |
| transfer_id | UUID | FK, UNIQUE | Связанный перевод |
| created_at | TIMESTAMPTZ | NOT NULL | Дата создания |

## 4. TRANSFER_STATUS_HISTORY

История изменения статусов перевода.

| Поле | Тип | Ограничения | Описание |
|---|---|---|---|
| id | UUID | PK | Идентификатор записи |
| transfer_id | UUID | FK, NOT NULL | Перевод |
| status | VARCHAR(20) | NOT NULL | Статус |
| reason | VARCHAR(500) | NULL | Причина |
| changed_at | TIMESTAMPTZ | NOT NULL | Дата изменения |

# Ledger Service — ERD

## 1. ACCOUNTS

Финансовые счета пользователей и системные счета.

| Поле | Тип | Ограничения | Описание |
|---|---|---|---|
| id | UUID | PK | Идентификатор счёта |
| owner_user_id | UUID | NULL | Владелец счёта |
| account_type | VARCHAR(64) | NOT NULL | USER или SYSTEM |
| currency | VARCHAR(6) | NOT NULL | RUB, EUR, USD |
| status | VARCHAR(20) | NOT NULL | ACTIVE, BLOCKED, CLOSED |
| created_at | TIMESTAMP | NOT NULL | Дата создания |

## 2. ACCOUNT_BALANCES

Текущее состояние баланса счёта.

| Поле | Тип | Ограничения | Описание |
|---|---|---|---|
| account_id | UUID | PK, FK | Ссылка на ACCOUNTS |
| balance_minor | BIGINT | NOT NULL | Баланс в минимальных единицах |
| updated_at | TIMESTAMP | NOT NULL | Дата обновления |

## 3. LEDGER_TRANSACTIONS

Одна завершённая финансовая операция.

| Поле | Тип | Ограничения | Описание |
|---|---|---|---|
| id | UUID | PK | Идентификатор операции |
| operation_id | UUID | UNIQUE, NOT NULL | Идентификатор бизнес-операции |
| operation_type | VARCHAR(30) | NOT NULL | TOP_UP, TRANSFER |
| status | VARCHAR(20) | NOT NULL | Статус операции |
| created_at | TIMESTAMP | NOT NULL | Дата создания |

## 4. LEDGER_ENTRIES

Отдельные записи движения денег (Double-entry).

| Поле | Тип | Ограничения | Описание |
|---|---|---|---|
| id | UUID | PK | Идентификатор записи |
| transaction_id | UUID | FK, NOT NULL | Финансовая операция |
| account_id | UUID | FK, NOT NULL | Счёт |
| amount_minor | BIGINT | NOT NULL | Сумма со знаком |
| currency | VARCHAR(6) | NOT NULL | Валюта |
| created_at | TIMESTAMP | NOT NULL | Дата создания |

## 5. OUTBOX_EVENTS

Буфер для надежной публикации событий в Kafka.

| Поле | Тип | Ограничения | Описание |
|---|---|---|---|
| id | UUID | PK | Идентификатор события |
| aggregate_type | VARCHAR(255) | NOT NULL | Тип агрегата ( ACCOUNT ) |
| aggregate_id | VARCHAR(255) | NOT NULL | ID счета |
| event_type | VARCHAR(255) | NOT NULL | TOP_UP |
| payload | TEXT | NOT NULL | JSON с данными события |
| trace_id | VARCHAR(64) | NULL | TraceId исходного запроса для сквозной трассировки |
| span_id | VARCHAR(64) | NULL | SpanId исходного запроса для сквозной трассировки |
| processed | BOOLEAN | NOT NULL | Статус обработки |
| created_at | TIMESTAMP | NOT NULL | Дата создания |

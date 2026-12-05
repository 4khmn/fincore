# Ledger Service — API

## Назначение

Ledger Service отвечает за финансовые счета, балансы и движение денежных средств.

Это единственный сервис, который изменяет финансовое состояние счетов и создаёт финансовые записи.

Base path: /api/v1

ДОКУМЕНТАЦИЯ ДОСТУПНА ПО АДРЕСУ: http://localhost:8082/swagger-ui/index.html#/

## 1. Создание счёта

POST /accounts

Авторизация: обязательна.

Request:

{
"currency": "RUB"
}

Response: 201 Created

{
"id": "account-uuid",
"currency": "RUB",
"balance": "0.00",
"accountStatus": "ACTIVE",
"createdAt": "2026-11-18T10:00:00Z"
}

Ошибки:
- 400 — неподдерживаемая валюта или превышен лимит счетов.
- 401 — пользователь не авторизован.

Правила:
- Счёт принадлежит пользователю из JWT.
- Поддерживаемые валюты: RUB, EUR, USD.
- Один пользователь может иметь максимум пять счетов.
- Повторение валют разрешено.
- Новый счёт всегда имеет нулевой баланс.

## 2. Получение списка счетов

GET /accounts

Авторизация: обязательна.

Response: 200 OK

[
{
"id": "account-uuid-1",
"currency": "RUB",
"balance": "1500.50",
"accountStatus": "ACTIVE",
"createdAt": "2026-11-18T10:00:00Z"
}
]

Возвращаются только счета текущего пользователя.

## 3. Получение информации о счёте

GET /accounts/{id}

Авторизация: обязательна.

Response: 200 OK

{
"id": "account-uuid",
"currency": "RUB",
"balance": "1500.50",
"accountStatus": "ACTIVE",
"createdAt": "2026-11-18T10:00:00Z"
}

Ошибки:
- 401 — пользователь не авторизован.
- 404 — счёт не найден или не принадлежит пользователю.

## 4. Виртуальное пополнение

POST /accounts/{id}/top-ups

Авторизация: обязательна.

Headers:
- Idempotency-Key: UUID

Request:

{
"amount": "1500.50"
}

Response: 201 Created

{
"transactionId": "transaction-uuid",
"accountId": "account-uuid",
"amount": "1500.50",
"currency": "RUB",
"status": "COMPLETED"
}

Ошибки:
- 400 — некорректная сумма.
- 401 — пользователь не авторизован.
- 404 — счёт не найден или не принадлежит пользователю.
- 409 — конфликт idempotency key (несовпадение хэша запроса).

Правила:
- Сумма должна быть больше нуля.
- Пополнение использует паттерн Transactional Outbox для публикации событий в Kafka.

## 5. Общий баланс в конкретной валюте

GET /accounts/summary-balance?currency=RUB

Авторизация: обязательна.

Response: 200 OK

{
"currency": "RUB",
"balance": "1500.50",
"lastUpdate": "2026-11-18T10:00:00Z"
}

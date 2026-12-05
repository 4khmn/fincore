# Transfer Service — API

## Назначение

Transfer Service управляет жизненным циклом переводов между пользователями и историей операций.

Base path: /api/v1

ДОКУМЕНТАЦИЯ ДОСТУПНА ПО АДРЕСУ: http://localhost:8083/swagger-ui/index.html#/

## 1. Создание перевода

POST /transfers

Авторизация: обязательна.

Headers:
- Authorization: Bearer <JWT>
- Idempotency-Key: UUID

Request:

{
"fromAccountId": "account-uuid-1",
"toAccountId": "account-uuid-2",
"receiverUserId": "user-uuid-2",
"amount": "3000.00",
"description": "Optional description"
}

Response: 201 Created

{
"id": "transfer-uuid",
"fromAccountId": "account-uuid-1",
"toAccountId": "account-uuid-2",
"amount": "3000.00",
"currency": "RUB",
"status": "COMPLETED",
"description": "Optional description",
"createdAt": "2026-11-18T10:00:00Z",
"updatedAt": "2026-11-18T10:00:01Z"
}

## 2. Получение перевода по ID

GET /transfers/{id}

Авторизация: обязательна.

Response: 200 OK (аналогичен ответу создания перевода)

## 3. Получение списка операций текущего пользователя

GET /operations

Авторизация: обязательна.

Query parameters:
- page — номер страницы (по умолчанию 0)
- size — размер страницы (по умолчанию 20)
- sort — параметры сортировки

Response: 200 OK (Page<OperationResponseDto>)

{
"content": [
{
"id": "operation-uuid",
"senderAccountId": "account-uuid-1",
"receiverAccountId": "account-uuid-2",
"operationType": "TRANSFER",
"status": "COMPLETED",
"amount": "3000.00",
"currency": "RUB",
"referenceId": "transfer-or-transaction-uuid",
"createdAt": "2026-11-18T10:00:00Z"
}
],
"pageable": "INSTANCE",
"totalElements": 1,
"totalPages": 1
}

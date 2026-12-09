# Transfer Service — API

## Назначение

Transfer Service управляет жизненным циклом переводов между пользователями и историей операций.

Base path: `/api/v1`

ДОКУМЕНТАЦИЯ ДОСТУПНА ПО АДРЕСУ: http://localhost:8083/swagger-ui/index.html#/

## 1. Создание перевода

`POST /transfers`

Авторизация: обязательна.

Headers:
* `Authorization: Bearer <JWT>`
* `Idempotency-Key: UUID`

Request:

```json
{
  "fromAccountId": "account-uuid-1",
  "toAccountId": "account-uuid-2",
  "receiverUserId": "user-uuid-2",
  "amount": "3000.00",
  "description": "Optional description"
}
```

Response: `201 Created`

```json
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
```

## 2. Получение перевода по ID

`GET /transfers/{id}`

Авторизация: обязательна.

Response: `200 OK` (аналогичен ответу создания перевода)

## 3. Получение списка операций текущего пользователя

`GET /operations`

Авторизация: обязательна.

Query parameters:
* `page` — номер страницы (по умолчанию 0)
* `size` — размер страницы (по умолчанию 20)
* `sort` — параметры сортировки

Response: `200 OK` (Page<OperationResponseDto>)

```json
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
```

## 4. Обработка команд от Scheduler Service (Kafka)

Transfer Service является потребителем команд от Scheduler Service и publischerом результатов выполнения.

### 4.1. Приём команды на выполнение запланированного перевода

* Топик: `scheduler.transfer.commands`
* Группа потребителей: `transfer-service-group`
* Формат сообщения: JSON (`ScheduledTransferCommandDto`)

Поля команды:
* `executionId` (UUID) — идентификатор запуска.
* `executionKey` (строка) — ключ идемпотентности (`scheduleId:epochMillis`).
* `scheduleId` (UUID) — идентификатор расписания.
* `fromAccountId` (UUID) — счёт отправителя.
* `toAccountId` (UUID) — счёт получателя.
* `amountMinor` (long) — сумма в минимальных единицах.
* `currency` (строка) — валюта.

Логика обработки:
1. Проверяется идемпотентность по `executionKey` (таблица `scheduled_transfer_executions`). Если запуск уже обрабатывался — команду пропускают.
2. Через gRPC `LedgerService.CheckAccounts` проверяются счета: существование, владение `fromAccountId` текущим пользователем, совпадение валют счетов.
3. Создаётся перевод через `createTransfer` с ключом идемпотентности, полученным из `executionKey`.
4. Результат фиксируется в `scheduled_transfer_executions` (статус `COMPLETED` / `FAILED`).
5. Публикуется событие результата в топик `transfer.scheduled.results`.

### 4.2. Публикация результата выполнения

* Топик: `transfer.scheduled.results`
* Ключ сообщения: `executionKey`
* Формат сообщения: JSON (`ScheduledTransferResultDto`)

Поля события:
* `executionId` (UUID)
* `executionKey` (строка)
* `scheduleId` (UUID)
* `fromAccountId` (UUID)
* `toAccountId` (UUID)
* `amount` (BigDecimal)
* `currency` (строка)
* `status` (`COMPLETED` или `FAILED`)
* `reason` (строка, nullable) — причина ошибки
* `transferId` (UUID, nullable) — идентификатор перевода
* `processedAt` (OffsetDateTime)

---

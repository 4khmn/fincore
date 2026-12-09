# Scheduler Service — Бизнес-логика и жизненный цикл

## 1. Назначение и границы ответственности

**Scheduler Service** отвечает за управление расписаниями отложенных (`ONCE`) и регулярных (`RECURRING`) переводов, а также за надёжную инициализацию их выполнения в заданное время.

* **Что делает:**
  * Валидирует и сохраняет параметры расписаний (`SCHEDULED_OPERATIONS`).
  * Управляет триггерами времени через **Quartz Scheduler (JDBC JobStore)**.
  * Фиксирует каждое конкретное срабатывание (`SCHEDULED_EXECUTIONS`).
  * Публикует команды на выполнение перевода в Kafka через **Transactional Outbox** (`OUTBOX_EVENTS`).
  * Принимает события с результатами переводов от `Transfer Service` и обновляет историю запусков.
* **Чего НЕ делает:**
  * Не хранит и не изменяет балансы счетов.
  * Не проводит финансовые транзакции самостоятельно (делегирует это `Transfer Service`).
  * Не проверяет балансы и не списывает деньги — это делает `Transfer Service` + `Ledger Service`.

---

## 2. Основные сущности

| Сущность | Таблица | Назначение |
|---|---|---|
| **Расписание** | `scheduled_operations` | Бизнес-правило перевода (счета, сумма, валюта, тип расписания, статус, время следующего запуска). |
| **Выполнение** | `scheduled_executions` | Конкретный факт срабатывания расписания в определённый момент времени (`scheduled_for`). Хранит статус выполнения и связь с `transfer_id`. |
| **Outbox-событие** | `outbox_events` | Буфер событий для гарантированной доставки команд в Kafka в рамках локальной транзакции БД. |
| **Quartz Job / Trigger** | `qrtz_*` | Служебные таблицы планировщика, отвечающие за отсчёт времени и кластерную координацию. |

---

## 3. Жизненный цикл: сквозной флоу

### Шаг 1. Создание расписания (`POST /api/v1/schedules`)

1. Клиент отправляет запрос на создание `ONCE` или `RECURRING` расписания.
2. Сервис извлекает `ownerUserId` из JWT и валидирует входные данные:
   * `fromAccountId` не равен `toAccountId` (перевод самому себе запрещён).
   * Счёт `fromAccountId` принадлежит пользователю `ownerUserId` (проверка через gRPC `LedgerService.CheckAccounts`).
   * Валюты счетов `fromAccountId` и `toAccountId` совпадают.
   * Валюта из поля `currency` запроса совпадает с валютой счетов.
   * Сумма больше `0` (переводится в минимальные единицы `amount_minor`).
   * Для `ONCE`: `executeAt` задан и находится в будущем.
   * Для `RECURRING`: `cronExpression` и `timeZone` валидны; вычисляется `nextExecutionAt`.
3. В **одной транзакции БД**:
   * Сохраняется запись в `scheduled_operations` со статусом `ACTIVE`.
   * Регистрируется `JobDetail` и `Trigger` в Quartz (так как используется JDBC JobStore, данные Quartz записываются в ту же БД).
4. Пользователю возвращается `201 Created` с `id` расписания и `nextExecutionAt`.

### Шаг 2. Срабатывание триггера Quartz (Инициализация запуска)

Когда наступает время запуска, Quartz вызывает метод `execute(JobExecutionContext)` соответствующего `Job`:

1. Из контекста Quartz извлекаются `scheduleId` и плановое время запуска `scheduledFor` (`context.getScheduledFireTime()`).
2. Загружается запись из `scheduled_operations`.
   * **Проверка актуальности:** если статус расписания не `ACTIVE` (например, пользователь успел отменить его в миллисекунду до срабатывания), выполнение прерывается без создания запуска.
3. Формируется детерминированный идемпотентный ключ запуска:
   ```text
   execution_key = "{scheduleId}:{scheduledFor_epoch_millis}"
   ```
4. В **одной локальной транзакции БД**:
   * В `scheduled_executions` вставляется запись:
     * `status = PROCESSING`;
     * `scheduled_for = scheduledFor`;
     * `transfer_id = NULL`.
     * *Если запись с таким `execution_key` уже существует (сработал дубль триггера), транзакция корректно завершается без повторной постановки команды.*
   * В `outbox_events` сохраняется событие `ExecuteScheduledTransferCommand` с `aggregate_id = execution.id` и `payload` (содержит `executionId`, `executionKey`, `scheduleId`, `fromAccountId`, `toAccountId`, `amountMinor`, `currency`).
   * Обновляется `scheduled_operations`:
     * Для `RECURRING`: рассчитывается и обновляется новое `next_execution_at` (следующее срабатывание по триггеру Quartz).
     * Для `ONCE`: `next_execution_at = NULL`. **Статус расписания остаётся `ACTIVE` до получения обратного события от `Transfer Service`** (финальный статус `COMPLETED` или `FAILED` ставится в шаге 4).
5. Транзакция фиксируется.

### Шаг 3. Публикация команды в Kafka (Outbox Publisher)

1. Фоновый воркер (Outbox Publisher) периодически вычитывает из `outbox_events` записи, где `published_at IS NULL` (с блокировкой `FOR UPDATE SKIP LOCKED` для работы в нескольких инстансах).
2. Публикует сообщение в Kafka-топик `scheduler.transfer.commands`, используя `executionKey` как ключ партиционирования. Сообщение передаётся как JSON-объект.
3. После подтверждения от брокера проставляет `published_at = now()`.

### Шаг 4. Выполнение перевода и обратная связь от `Transfer Service`

1. `Transfer Service` вычитывает команду из Kafka-топика `scheduler.transfer.commands`.
2. Используя `executionKey` как **ключ идемпотентности**, проверяет, не выполнялся ли уже этот запуск (таблица `scheduled_transfer_executions`):
   * Если запуск уже обрабатывался — повторно публикует событие с результатом (без повторного списания денег).
   * Если нет — создаёт перевод через `Ledger Service` и фиксирует результат.
3. `Transfer Service` публикует событие результата в ответный Kafka-топик `transfer.scheduled.results`:
   * `TransferCompletedEvent` (`executionId`, `executionKey`, `scheduleId`, `transferId`, `completedAt`).
   * `TransferFailedEvent` (`executionId`, `executionKey`, `scheduleId`, `reason`, `failedAt`).
4. **Consumer в `Scheduler Service`** (`ScheduledTransferResultConsumer`) читает событие результата и в транзакции БД:
   * Находит запись в `scheduled_executions` по `execution_key`.
   * Проверяет идемпотентность: если статус уже финальный (`COMPLETED` или `FAILED`), событие игнорируется.
   * Записывает `transfer_id`, обновляет `status` (`COMPLETED` / `FAILED`) и проставляет `executed_at`.
   * Если тип родительского расписания — `ONCE`, обновляет статус в `scheduled_operations` на `COMPLETED` (или `FAILED` при критической ошибке).
   * Для `RECURRING` расписание остаётся `ACTIVE` — следующий запуск произойдёт по cron-расписанию.

---

## 4. Изменение и отмена расписания

### Изменение параметров (`PATCH /api/v1/schedules/{scheduleId}`)

* Допускается только для расписаний в статусе `ACTIVE`.
* Обновляет поля в `scheduled_operations` (например, `amount_minor`).
* **Важно:** уже созданные записи в `scheduled_executions` и отправленные в Kafka команды **не изменяются** — новая сумма применится только к будущим срабатываниям Quartz.

### Отмена расписания (`DELETE /api/v1/schedules/{scheduleId}`)

* В одной транзакции БД:
  * Статус в `scheduled_operations` меняется на `CANCELLED`, `next_execution_at = NULL`.
  * Триггер/джоба удаляется (или ставится на паузу) из Quartz (`scheduler.deleteJob(...)`).
* **Важно:** отмена расписания останавливает только будущие запуски. Если конкретное выполнение уже ушло в `Transfer Service`, оно дойдёт до своего логического завершения (`COMPLETED` или `FAILED`) независимо от отмены расписания.

---

## 5. Гарантии надёжности и краевые случаи

| Сценарий | Как решается в архитектуре |
|---|---|
| **Quartz сработал дважды на один тик** | Уникальный индекс по `execution_key` в `scheduled_executions` не даёт создать второй запуск. |
| **Сервис упал после записи запуска, но до отправки в Kafka** | Transactional Outbox гарантирует, что событие сохранено в той же транзакции и будет отправлено после рестарта. |
| **Kafka доставила команду дважды** | `Transfer Service` проверяет идемпотентность по `executionKey` и не списывает деньги повторно. |
| **Обратное событие от Transfer Service пришло дважды** | Consumer в `Scheduler Service` проверяет, не находится ли `scheduled_executions` уже в финальном статусе. |
| **Несколько инстансов Scheduler Service** | Quartz JDBC JobStore координирует триггеры через локи БД; Outbox Publisher использует `FOR UPDATE SKIP LOCKED`. |
| **Перевод самому себе** | Блокируется на валидации в `Scheduler Service` до любого вызова `Transfer Service` (HTTP 400). |
| **Несовпадение валют** | Блокируется через gRPC `LedgerService.CheckAccounts` и сверку с полем `currency` запроса (HTTP 400). |

---

--liquibase formatted sql

--changeset scheduler:001-init

CREATE TABLE scheduled_operations (
        id                UUID PRIMARY KEY,
        owner_user_id     UUID         NOT NULL,
        from_account_id   UUID         NOT NULL,
        to_account_id     UUID         NOT NULL,
        amount_minor      BIGINT       NOT NULL CHECK (amount_minor > 0),
        currency          VARCHAR(3)   NOT NULL,
        schedule_type     VARCHAR(20)  NOT NULL,
        execute_at        TIMESTAMPTZ  NULL,
        cron_expression   VARCHAR(100) NULL,
        time_zone         VARCHAR(100) NOT NULL,
        status            VARCHAR(20)  NOT NULL,
        next_execution_at TIMESTAMPTZ  NULL,
        created_at        TIMESTAMPTZ  NOT NULL,
        updated_at        TIMESTAMPTZ  NOT NULL,

        CONSTRAINT chk_schedule_type CHECK (schedule_type IN ('ONCE', 'RECURRING')),
        CONSTRAINT chk_schedule_status CHECK (status IN ('ACTIVE', 'PAUSED', 'COMPLETED', 'CANCELLED', 'FAILED')),
        CONSTRAINT chk_schedule_params CHECK (
          (schedule_type = 'ONCE' AND execute_at IS NOT NULL AND cron_expression IS NULL)
              OR
          (schedule_type = 'RECURRING' AND cron_expression IS NOT NULL)
          )
);


CREATE TABLE scheduled_executions (
      id                     UUID PRIMARY KEY,
      scheduled_operation_id UUID         NOT NULL,
      execution_key          VARCHAR(255) NOT NULL,
      transfer_id            UUID         NULL,
      status                 VARCHAR(20)  NOT NULL,
      scheduled_for          TIMESTAMPTZ  NOT NULL,
      executed_at            TIMESTAMPTZ  NULL,
      created_at             TIMESTAMPTZ  NOT NULL,

      CONSTRAINT fk_executions_operation
          FOREIGN KEY (scheduled_operation_id) REFERENCES scheduled_operations (id) ON DELETE CASCADE,
      CONSTRAINT uq_scheduled_executions_key UNIQUE (execution_key),
      CONSTRAINT chk_execution_status CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED', 'RETRYING'))
);


CREATE TABLE outbox_events (
       id           UUID PRIMARY KEY,
       aggregate_id UUID         NOT NULL,
       event_type   VARCHAR(100) NOT NULL,
       payload      JSONB        NOT NULL,
       created_at   TIMESTAMPTZ  NOT NULL,
       published_at TIMESTAMPTZ  NULL
);

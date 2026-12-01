
--liquibase formatted sql

--changeset denis:001-init

CREATE TABLE transfers (
   id UUID PRIMARY KEY,
   sender_user_id UUID NOT NULL,
   receiver_user_id UUID NOT NULL,
   from_account_id UUID NOT NULL,
   to_account_id UUID NOT NULL,
   amount_minor BIGINT NOT NULL,
   currency VARCHAR(3) NOT NULL,
   status VARCHAR(20) NOT NULL,
   description VARCHAR(500),
   created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
   updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

   CONSTRAINT chk_transfer_amount
       CHECK (amount_minor > 0),

   CONSTRAINT chk_transfer_different_accounts
       CHECK (from_account_id <> to_account_id),

   CONSTRAINT chk_transfer_currency
       CHECK (currency IN ('RUB', 'EUR', 'USD')),

   CONSTRAINT chk_transfer_status
       CHECK (status IN (
                         'PENDING',
                         'PROCESSING',
                         'COMPLETED',
                         'FAILED',
                         'CANCELLED'
           ))
);

CREATE TABLE idempotency_records (
     id UUID PRIMARY KEY,
     user_id UUID NOT NULL,
     idempotency_key UUID NOT NULL,
     request_hash VARCHAR(64) NOT NULL,
     transfer_id UUID,
     created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

     CONSTRAINT uq_idempotency_user_key
         UNIQUE (user_id, idempotency_key),

     CONSTRAINT uq_idempotency_transfer
         UNIQUE (transfer_id),

     CONSTRAINT fk_idempotency_transfer
         FOREIGN KEY (transfer_id)
             REFERENCES transfers(id)
);

CREATE TABLE transfer_status_history (
     id UUID PRIMARY KEY,
     transfer_id UUID NOT NULL,
     status VARCHAR(20) NOT NULL,
     reason VARCHAR(500),
     changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

     CONSTRAINT fk_status_history_transfer
         FOREIGN KEY (transfer_id)
             REFERENCES transfers(id),

     CONSTRAINT chk_history_status
         CHECK (status IN (
                           'PENDING',
                           'PROCESSING',
                           'COMPLETED',
                           'FAILED',
                           'CANCELLED'
             ))
);

--liquibase formatted sql

--changeset denis_akhmin:006-add-ledger-indexes

CREATE INDEX idx_accounts_owner_user_id
    ON accounts (owner_user_id);

CREATE INDEX idx_accounts_type_currency
    ON accounts (account_type, currency);

CREATE INDEX idx_ledger_entries_transaction_id
    ON ledger_entries (transaction_id);

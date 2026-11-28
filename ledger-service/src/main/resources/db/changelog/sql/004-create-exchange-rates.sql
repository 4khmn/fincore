--liquibase formatted sql

--changeset denis_akhmin:004-create-exchange-rates

CREATE TABLE exchange_rates (
        id UUID PRIMARY KEY,
        base_currency VARCHAR(6) NOT NULL,
        quote_currency VARCHAR(6) NOT NULL,
        rate NUMERIC(20, 10) NOT NULL,
        source_updated_at TIMESTAMP NOT NULL,
        fetched_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

        CONSTRAINT uq_exchange_rates_currencies
            UNIQUE (base_currency, quote_currency),

        CONSTRAINT chk_exchange_rates_positive
            CHECK (rate > 0)
);
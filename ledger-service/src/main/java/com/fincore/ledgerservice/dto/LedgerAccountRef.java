package com.fincore.ledgerservice.dto;

import com.fincore.ledgerservice.entity.Account;
import com.fincore.ledgerservice.entity.enums.Currency;

import java.util.UUID;

public record LedgerAccountRef(
        UUID accountId,
        Currency currency
) {
    public static LedgerAccountRef from(Account account) {
        return new LedgerAccountRef(account.getId(), account.getCurrency());
    }

    public static LedgerAccountRef from(SystemAccountMetadata metadata) {
        return new LedgerAccountRef(metadata.id(), metadata.currency());
    }
}

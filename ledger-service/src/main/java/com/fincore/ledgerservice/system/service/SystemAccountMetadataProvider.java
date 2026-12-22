package com.fincore.ledgerservice.system.service;

import com.fincore.ledgerservice.cache.CacheNames;
import com.fincore.ledgerservice.dto.SystemAccountMetadata;
import com.fincore.ledgerservice.entity.Account;
import com.fincore.ledgerservice.entity.enums.AccountType;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.repository.AccountRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SystemAccountMetadataProvider {

    private final AccountRepository accountRepository;

    @Cacheable(cacheNames = CacheNames.SYSTEM_ACCOUNTS, key = "#root.args[0].name()")
    public SystemAccountMetadata getByCurrency(Currency currency) {
        Account account = accountRepository.findByAccountTypeAndCurrency(AccountType.SYSTEM, currency)
                .orElseThrow(() -> new EntityNotFoundException(
                        "System account with currency: " + currency.name() + " not found"
                ));
        return SystemAccountMetadata.from(account);
    }
}

package com.fincore.ledgerservice.system.service;

import com.fincore.ledgerservice.cache.CacheNames;
import com.fincore.ledgerservice.dto.SystemAccountMetadata;
import com.fincore.ledgerservice.entity.Account;
import com.fincore.ledgerservice.entity.enums.AccountType;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.repository.AccountRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class SystemAccountMetadataProvider {

    private final AccountRepository accountRepository;

    @Cacheable(cacheNames = CacheNames.SYSTEM_ACCOUNTS, key = "#root.args[0].name()")
    public SystemAccountMetadata getByCurrency(Currency currency) {
        log.info("Resolving system account metadata for currency: {}", currency);
        Account account = accountRepository.findByAccountTypeAndCurrency(AccountType.SYSTEM, currency)
                .orElseThrow(() -> new EntityNotFoundException(
                        "System account with currency: " + currency.name() + " not found"
                ));
        log.info("Resolved system account metadata for currency: {}, accountId: {}", currency, account.getId());
        return SystemAccountMetadata.from(account);
    }
}

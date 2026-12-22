package com.fincore.ledgerservice.system.service;

import com.fincore.ledgerservice.dto.SystemAccountMetadata;
import com.fincore.ledgerservice.entity.Account;
import com.fincore.ledgerservice.entity.enums.AccountStatus;
import com.fincore.ledgerservice.entity.enums.AccountType;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.repository.AccountRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SystemAccountMetadataProviderTest {

    @Mock
    private AccountRepository accountRepository;

    @InjectMocks
    private SystemAccountMetadataProvider provider;

    @Test
    void getByCurrency_shouldMapSystemAccountMetadata() {
        UUID accountId = UUID.randomUUID();
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 23, 10, 15);

        Account account = new Account();
        account.setId(accountId);
        account.setAccountType(AccountType.SYSTEM);
        account.setCurrency(Currency.RUB);
        account.setStatus(AccountStatus.ACTIVE);
        account.setCreatedAt(createdAt);

        when(accountRepository.findByAccountTypeAndCurrency(AccountType.SYSTEM, Currency.RUB))
                .thenReturn(Optional.of(account));

        SystemAccountMetadata metadata = provider.getByCurrency(Currency.RUB);

        assertThat(metadata.id()).isEqualTo(accountId);
        assertThat(metadata.accountType()).isEqualTo(AccountType.SYSTEM);
        assertThat(metadata.currency()).isEqualTo(Currency.RUB);
        assertThat(metadata.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(metadata.createdAt()).isEqualTo(createdAt);
    }

    @Test
    void getByCurrency_shouldThrowEntityNotFoundException_whenSystemAccountMissing() {
        when(accountRepository.findByAccountTypeAndCurrency(AccountType.SYSTEM, Currency.EUR))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> provider.getByCurrency(Currency.EUR))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("System account with currency: EUR not found");
    }
}

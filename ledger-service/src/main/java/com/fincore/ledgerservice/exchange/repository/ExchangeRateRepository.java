package com.fincore.ledgerservice.exchange.repository;

import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.exchange.entity.ExchangeRate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExchangeRateRepository extends JpaRepository<ExchangeRate, UUID> {

    Optional<ExchangeRate> findByBaseCurrencyAndQuoteCurrency(
            Currency baseCurrency,
            Currency quoteCurrency
    );

    List<ExchangeRate> findByBaseCurrency(Currency baseCurrency);
}

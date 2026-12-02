package com.fincore.ledgerservice.service;

import com.fincore.ledgerservice.entity.Account;
import com.fincore.ledgerservice.entity.LedgerEntry;
import com.fincore.ledgerservice.entity.LedgerTransaction;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.entity.enums.LedgerTransactionOperationType;
import com.fincore.ledgerservice.entity.enums.LedgerTransactionStatus;
import com.fincore.ledgerservice.repository.LedgerEntryRepository;
import com.fincore.ledgerservice.repository.LedgerTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LedgerTransactionService {

    private final LedgerTransactionRepository ledgerTransactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    public LedgerTransaction createAndSaveLedgerTransactionAndEntries(
            UUID operationId,
            LedgerTransactionOperationType operationType,
            Account accountFrom,
            Account accountTo,
            long amountMinor
    ) {
        LedgerTransaction transaction = createLedgerTransaction(operationId, operationType);
        transaction = ledgerTransactionRepository.save(transaction);
        LedgerEntry ledgerEntry1 = createLedgerEntry(transaction, accountFrom, -amountMinor, accountFrom.getCurrency());
        LedgerEntry ledgerEntry2 = createLedgerEntry(transaction, accountTo, amountMinor, accountTo.getCurrency());
        ledgerEntryRepository.saveAll(List.of(ledgerEntry1, ledgerEntry2));

        return transaction;
    }


    public Optional<LedgerTransaction> findByOperationId(UUID operationId) {
        return ledgerTransactionRepository.findByOperationId(operationId);
    }

    private LedgerTransaction createLedgerTransaction(UUID operationId, LedgerTransactionOperationType operationType) {
        LedgerTransaction transaction = new LedgerTransaction();
        transaction.setOperationId(operationId);
        transaction.setOperationType(operationType);
        transaction.setStatus(LedgerTransactionStatus.COMPLETED);
        transaction.setCreatedAt(LocalDateTime.now());
        return transaction;
    }

    private LedgerEntry createLedgerEntry(
            LedgerTransaction transaction,
            Account account,
            long amountMinor,
            Currency currency
    ) {
        return LedgerEntry.builder()
            .transaction(transaction)
            .account(account)
            .amountMinor(amountMinor)
            .currency(currency)
            .createdAt(LocalDateTime.now())
            .build();
    }
}

package com.fincore.ledgerservice.service;


import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincore.ledgerservice.dto.AccountCreateDto;
import com.fincore.ledgerservice.dto.AccountResponseDto;
import com.fincore.ledgerservice.dto.LedgerAccountRef;
import com.fincore.ledgerservice.dto.SystemAccountMetadata;
import com.fincore.ledgerservice.dto.TopUpRequestDto;
import com.fincore.ledgerservice.dto.TopUpResponseDto;
import com.fincore.ledgerservice.dto.SummaryBalancesDto;
import com.fincore.ledgerservice.dto.TopUpEventDto;
import com.fincore.ledgerservice.entity.Account;
import com.fincore.ledgerservice.entity.AccountBalance;
import com.fincore.ledgerservice.entity.IdempotencyRecord;
import com.fincore.ledgerservice.entity.LedgerTransaction;
import com.fincore.ledgerservice.entity.OutboxEvent;
import com.fincore.ledgerservice.entity.enums.AccountStatus;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.entity.enums.LedgerTransactionOperationType;
import com.fincore.ledgerservice.exception.AccountCreationException;
import com.fincore.ledgerservice.exception.MissMatchIdempotencyKeyException;
import com.fincore.ledgerservice.exchange.service.ExchangeRateService;
import com.fincore.ledgerservice.logging.TraceContext;
import com.fincore.ledgerservice.mapper.AccountMapper;
import com.fincore.ledgerservice.repository.AccountRepository;
import com.fincore.ledgerservice.repository.IdempotencyRecordRepository;
import com.fincore.ledgerservice.repository.AccountBalanceRepository;
import com.fincore.ledgerservice.repository.OutboxEventRepository;
import com.fincore.ledgerservice.system.service.SystemAccountMetadataProvider;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class AccountServiceImpl implements AccountService {

    private final AccountRepository accountRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final AccountBalanceRepository accountBalanceRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ExchangeRateService exchangeRateService;
    private final LedgerTransactionService ledgerTransactionService;
    private final SystemAccountMetadataProvider systemAccountMetadataProvider;
    private final AccountMapper mapper;
    private final ObjectMapper objectMapper;


    @Override
    @Transactional
    public AccountResponseDto createAccount(AccountCreateDto accountCreateDto, UUID ownerId) {
        log.info("Creating account for user: {}, currency: {}", ownerId, accountCreateDto.accountCurrency());
        validateAccountCreation(ownerId);

        Account account = mapper.toEntity(accountCreateDto);
        account.setOwnerUserId(ownerId);
        addAccountBalance(account);
        account.setCreatedAt(LocalDateTime.now());
        Account saved = accountRepository.save(account);

        log.info("Account: {} was successfully created for user: {}", saved.getId(), ownerId);
        return mapper.toDto(saved);
    }


    @Override
    @Transactional(readOnly = true)
    public List<AccountResponseDto> getAllAccountsByUser(UUID ownerId) {
        log.info("Fetching accounts for user: {}", ownerId);
        List<Account> accounts = accountRepository.findByOwnerUserId(ownerId);

        List<AccountResponseDto> result = accounts.stream().map(mapper::toDto).toList();
        log.info("Successfully fetched {} account(s) for user: {}", result.size(), ownerId);
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public AccountResponseDto getAccountById(UUID accountId, UUID ownerId) {
        log.info("Fetching account: {} for user: {}", accountId, ownerId);
        Account account = accountRepository.findByIdAndOwnerUserId(accountId, ownerId).orElseThrow(
                () -> new EntityNotFoundException("Account with id: " + accountId + " with user: " + ownerId + " not found")
        );

        log.info("Successfully fetched account: {} for user: {}", accountId, ownerId);
        return  mapper.toDto(account);
    }

    @Override
    @Transactional
    public TopUpResponseDto topUp(UUID accountId, UUID ownerId, TopUpRequestDto dto, UUID idempotencyKey) {
        log.info("Top-up request for account: {}, user: {}, idempotencyKey: {}", accountId, ownerId, idempotencyKey);

        long needToAddAmountMinor = toMinorUnits(dto.amount());
        validateTopUpAmountMinor(needToAddAmountMinor);

        Account account = getActiveAccountByIdAndOwnerUserId(accountId, ownerId);
        String requestHash = calculateRequestHash(accountId, needToAddAmountMinor, account.getCurrency());

        Optional<IdempotencyRecord> existingRecord =
                idempotencyRecordRepository.findByUserIdAndIdempotencyKey(ownerId, idempotencyKey);

        if (existingRecord.isPresent()) {
            IdempotencyRecord record = existingRecord.get();

            validateIdempotencyRecordHasSameHash(record, requestHash);
            log.info("Returning existing response for idempotencyKey: {}, transaction: {}", idempotencyKey, record.getTransaction().getId());
            return buildTopUpResponseDto(record.getTransaction(), dto.amount(), account);
        }

        SystemAccountMetadata systemAccountMetadata =
                systemAccountMetadataProvider.getByCurrency(account.getCurrency());
        AccountBalance systemBalance = accountBalanceRepository.findById(systemAccountMetadata.id())
                .orElseThrow(() -> new EntityNotFoundException(
                        "System account balance for account: " + systemAccountMetadata.id() + " not found"
                ));

        LedgerTransaction transaction = ledgerTransactionService.createAndSaveLedgerTransactionAndEntries(
                UUID.randomUUID(),
                LedgerTransactionOperationType.TOP_UP,
                LedgerAccountRef.from(systemAccountMetadata),
                LedgerAccountRef.from(account),
                needToAddAmountMinor);

        AccountBalance userBalance = account.getBalance();

        LocalDateTime now = LocalDateTime.now();

        systemBalance.setBalanceMinor(Math.subtractExact(systemBalance.getBalanceMinor(), needToAddAmountMinor));
        systemBalance.setUpdatedAt(now);

        userBalance.setBalanceMinor(Math.addExact(userBalance.getBalanceMinor(), needToAddAmountMinor));
        userBalance.setUpdatedAt(now);
        accountBalanceRepository.saveAll(List.of(systemBalance, userBalance));

        IdempotencyRecord idempotencyRecord = IdempotencyRecord.builder()
                .userId(ownerId)
                .idempotencyKey(idempotencyKey)
                .requestHash(requestHash)
                .transaction(transaction)
                .createdAt(LocalDateTime.now())
                .build();

        idempotencyRecordRepository.save(idempotencyRecord);

        saveTopUpOutboxEvent(transaction, account, needToAddAmountMinor, now);

        log.info("Top-up completed for account: {}, user: {}, transaction: {}", accountId, ownerId, transaction.getId());
        return buildTopUpResponseDto(transaction, dto.amount(), account);
    }

    private void saveTopUpOutboxEvent(LedgerTransaction transaction, Account account, long amountMinor, LocalDateTime now) {
        try {
            TopUpEventDto eventDto = new TopUpEventDto(
                    transaction.getId(),
                    account.getId(),
                    amountMinor,
                    account.getCurrency().name(),
                    transaction.getStatus().name(),
                    now
            );
            String payload = objectMapper.writeValueAsString(eventDto);
            OutboxEvent outboxEvent = OutboxEvent.builder()
                    .aggregateType("ACCOUNT")
                    .aggregateId(account.getId().toString())
                    .eventType("TOP_UP")
                    .payload(payload)
                    .traceId(TraceContext.getTraceId())
                    .spanId(TraceContext.getSpanId())
                    .processed(false)
                    .build();
            outboxEventRepository.save(outboxEvent);
            log.info("Created top-up outbox event for aggregateId: {}, transaction: {}, traceId: {}",
                    account.getId(), transaction.getId(), TraceContext.getTraceId());
        } catch (Exception e) {
            log.error("Failed to create outbox event for top-up", e);
            throw new RuntimeException("Failed to create outbox event", e);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public SummaryBalancesDto getSummaryBalance(UUID ownerId, Currency currency) {
        log.info("Calculating summary balance for user: {}, currency: {}", ownerId, currency);
        List<AccountResponseDto> accounts = getAllAccountsByUser(ownerId);


        BigDecimal summaryBalance = BigDecimal.ZERO;
        for (AccountResponseDto account : accounts) {
            BigDecimal convertedCurrency = exchangeRateService.getExchangeRate(account.currency(), currency);
            summaryBalance = summaryBalance.add(convertedCurrency.multiply(account.balance()));
        }
        SummaryBalancesDto result = new SummaryBalancesDto(
                currency,
                summaryBalance.setScale(2, RoundingMode.DOWN),
                exchangeRateService.getLastUpdated()
        );
        log.info("Summary balance calculated for user: {}, currency: {}, value: {}",
                ownerId, currency, result.balance());
        return result;
    }


    private void validateIdempotencyRecordHasSameHash(IdempotencyRecord record, String requestHash) {
        if (!record.getRequestHash().equals(requestHash)) {
            log.error("Idempotency key: {} already used with another request", record.getIdempotencyKey());
            throw new MissMatchIdempotencyKeyException(
                    "Idempotency key already used with another request"
            );
        }
    }

    private void validateTopUpAmountMinor(long needToAddAmountMinor) {
        if (needToAddAmountMinor <= 0 ) {
            log.error("Amount minor must be greater than zero: {}", needToAddAmountMinor);
            throw new IllegalArgumentException("Amount minor must be greater than zero");
        }
    }

    private Account getActiveAccountByIdAndOwnerUserId(UUID accountId, UUID ownerId) {
        Account account = accountRepository.findByIdAndOwnerUserId(accountId, ownerId).orElseThrow(
                () -> new EntityNotFoundException(
                        "Account with id: " + accountId + " with user: " + ownerId + " not found"
                )
        );

        if (account.getStatus() != AccountStatus.ACTIVE) {
            log.error("Account with id: " + accountId + " with user: " + ownerId + " is not active");
            throw new IllegalStateException(
                    "Account with id: " + accountId + " with user: " + ownerId + " is not active"
            );
        }
        return account;
    }


    private TopUpResponseDto buildTopUpResponseDto(LedgerTransaction transaction, String amountMinor, Account account) {
        return new TopUpResponseDto(
                transaction.getId(),
                account.getId(),
                amountMinor,
                account.getCurrency().name(),
                transaction.getStatus().name()
        );
    }

    private void validateAccountCreation(UUID ownerId){
        if (accountRepository.countActiveOrBlockedByOwnerUserId(ownerId) >= 5) {
            throw new AccountCreationException("This user (" + ownerId + ") already have 5 accounts");
        }
    }
    private void addAccountBalance(Account account) {
        AccountBalance accountBalance = new AccountBalance();
        accountBalance.setAccount(account);
        account.setBalance(accountBalance);
    }

    private long toMinorUnits(String amount) {
        return new BigDecimal(amount)
                .multiply(BigDecimal.valueOf(100))
                .longValueExact();
    }

    private String calculateRequestHash(UUID accountId, long amountMinor, Currency currency) {
        try {
            String data = accountId + ":" + amountMinor + ":" + currency;

            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(data.getBytes(StandardCharsets.UTF_8));

            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            log.error("SHA-256 algorithm not available", e);
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}

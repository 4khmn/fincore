package com.fincore.ledgerservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fincore.ledgerservice.dto.AccountCreateDto;
import com.fincore.ledgerservice.dto.AccountResponseDto;
import com.fincore.ledgerservice.dto.LedgerAccountRef;
import com.fincore.ledgerservice.dto.SummaryBalancesDto;
import com.fincore.ledgerservice.dto.SystemAccountMetadata;
import com.fincore.ledgerservice.dto.TopUpRequestDto;
import com.fincore.ledgerservice.dto.TopUpResponseDto;
import com.fincore.ledgerservice.entity.Account;
import com.fincore.ledgerservice.entity.AccountBalance;
import com.fincore.ledgerservice.entity.IdempotencyRecord;
import com.fincore.ledgerservice.entity.LedgerTransaction;
import com.fincore.ledgerservice.entity.OutboxEvent;
import com.fincore.ledgerservice.entity.enums.AccountStatus;
import com.fincore.ledgerservice.entity.enums.AccountType;
import com.fincore.ledgerservice.entity.enums.Currency;
import com.fincore.ledgerservice.entity.enums.LedgerTransactionOperationType;
import com.fincore.ledgerservice.entity.enums.LedgerTransactionStatus;
import com.fincore.ledgerservice.exception.AccountCreationException;
import com.fincore.ledgerservice.exception.MissMatchIdempotencyKeyException;
import com.fincore.ledgerservice.exchange.service.ExchangeRateService;
import com.fincore.ledgerservice.logging.TraceContext;
import com.fincore.ledgerservice.mapper.AccountMapper;
import com.fincore.ledgerservice.repository.AccountBalanceRepository;
import com.fincore.ledgerservice.repository.AccountRepository;
import com.fincore.ledgerservice.repository.IdempotencyRecordRepository;
import com.fincore.ledgerservice.repository.LedgerEntryRepository;
import com.fincore.ledgerservice.repository.LedgerTransactionRepository;
import com.fincore.ledgerservice.repository.OutboxEventRepository;
import com.fincore.ledgerservice.system.service.SystemAccountMetadataProvider;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;
    @Mock
    private IdempotencyRecordRepository idempotencyRecordRepository;
    @Mock
    private AccountBalanceRepository accountBalanceRepository;
    @Mock
    private LedgerTransactionRepository ledgerTransactionRepository;
    @Mock
    private OutboxEventRepository outboxEventRepository;
    @Mock
    private ExchangeRateService exchangeRateService;
    @Mock
    private LedgerEntryRepository ledgerEntryRepository;
    @Mock
    private LedgerTransactionService ledgerTransactionService;
    @Mock
    private SystemAccountMetadataProvider systemAccountMetadataProvider;
    @Mock
    private AccountMapper mapper;
    @Spy
    private ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @InjectMocks
    private AccountServiceImpl accountService;

    private UUID ownerId;
    private UUID accountId;
    private UUID idempotencyKey;
    private Account activeAccount;
    private Account systemAccount;
    private AccountBalance balance;
    private AccountBalance systemBalance;

    @BeforeEach
    void setUp() {
        ownerId = UUID.randomUUID();
        accountId = UUID.randomUUID();
        idempotencyKey = UUID.randomUUID();

        balance = new AccountBalance();
        balance.setAccountId(UUID.randomUUID());
        balance.setBalanceMinor(10_000L); // 100.00

        activeAccount = new Account();
        activeAccount.setId(accountId);
        activeAccount.setOwnerUserId(ownerId);
        activeAccount.setCurrency(Currency.RUB);
        activeAccount.setAccountType(AccountType.USER);
        activeAccount.setStatus(AccountStatus.ACTIVE);
        activeAccount.setBalance(balance);
        balance.setAccount(activeAccount);

        systemBalance = new AccountBalance();
        systemBalance.setAccountId(UUID.randomUUID());
        systemBalance.setBalanceMinor(1_000_000L);

        systemAccount = new Account();
        systemAccount.setId(UUID.randomUUID());
        systemAccount.setCurrency(Currency.RUB);
        systemAccount.setAccountType(AccountType.SYSTEM);
        systemAccount.setStatus(AccountStatus.ACTIVE);
        systemAccount.setBalance(systemBalance);
        systemBalance.setAccount(systemAccount);
    }


    @Test
    void createAccount_shouldCreateAndReturnDto_whenLimitNotReached() {
        AccountCreateDto createDto = new AccountCreateDto(Currency.USD);
        Account mappedEntity = new Account();
        mappedEntity.setCurrency(Currency.USD);

        Account savedEntity = new Account();
        savedEntity.setId(UUID.randomUUID());
        savedEntity.setOwnerUserId(ownerId);
        savedEntity.setCurrency(Currency.USD);
        savedEntity.setStatus(AccountStatus.ACTIVE);

        AccountResponseDto expectedDto = new AccountResponseDto(
                savedEntity.getId(), Currency.USD, BigDecimal.ZERO, AccountStatus.ACTIVE, LocalDateTime.now()
        );

        when(accountRepository.countActiveOrBlockedByOwnerUserId(ownerId)).thenReturn(4L);
        when(mapper.toEntity(createDto)).thenReturn(mappedEntity);
        when(accountRepository.save(mappedEntity)).thenReturn(savedEntity);
        when(mapper.toDto(savedEntity)).thenReturn(expectedDto);

        AccountResponseDto result = accountService.createAccount(createDto, ownerId);

        assertThat(result).isEqualTo(expectedDto);
        assertThat(mappedEntity.getOwnerUserId()).isEqualTo(ownerId);
        assertThat(mappedEntity.getCreatedAt()).isNotNull();
        assertThat(mappedEntity.getBalance()).isNotNull();
        assertThat(mappedEntity.getBalance().getAccount()).isSameAs(mappedEntity);
        verify(accountRepository).save(mappedEntity);
    }

    @Test
    void createAccount_shouldThrowAccountCreationException_whenUserHasFiveOrMoreAccounts() {
        AccountCreateDto createDto = new AccountCreateDto(Currency.EUR);
        when(accountRepository.countActiveOrBlockedByOwnerUserId(ownerId)).thenReturn(5L);

        assertThatThrownBy(() -> accountService.createAccount(createDto, ownerId))
                .isInstanceOf(AccountCreationException.class)
                .hasMessageContaining(ownerId.toString());

        verify(accountRepository, never()).save(any());
        verifyNoInteractions(mapper);
    }

    @Test
    void getAllAccountsByUser_shouldReturnMappedDtos() {
        Account acc1 = new Account();
        acc1.setId(UUID.randomUUID());
        Account acc2 = new Account();
        acc2.setId(UUID.randomUUID());

        AccountResponseDto dto1 = new AccountResponseDto(
                acc1.getId(), Currency.RUB, BigDecimal.TEN, AccountStatus.ACTIVE, LocalDateTime.now()
        );
        AccountResponseDto dto2 = new AccountResponseDto(
                acc2.getId(), Currency.USD, BigDecimal.ONE, AccountStatus.ACTIVE, LocalDateTime.now()
        );

        when(accountRepository.findByOwnerUserId(ownerId)).thenReturn(List.of(acc1, acc2));
        when(mapper.toDto(acc1)).thenReturn(dto1);
        when(mapper.toDto(acc2)).thenReturn(dto2);

        List<AccountResponseDto> result = accountService.getAllAccountsByUser(ownerId);

        assertThat(result).containsExactly(dto1, dto2);
    }

    @Test
    void getAllAccountsByUser_shouldReturnEmptyList_whenNoAccountsFound() {
        when(accountRepository.findByOwnerUserId(ownerId)).thenReturn(List.of());

        List<AccountResponseDto> result = accountService.getAllAccountsByUser(ownerId);

        assertThat(result).isEmpty();
    }

    @Test
    void getAccountById_shouldReturnDto_whenAccountExists() {
        AccountResponseDto expectedDto = new AccountResponseDto(
                accountId, Currency.RUB, BigDecimal.valueOf(100), AccountStatus.ACTIVE, LocalDateTime.now()
        );
        when(accountRepository.findByIdAndOwnerUserId(accountId, ownerId)).thenReturn(Optional.of(activeAccount));
        when(mapper.toDto(activeAccount)).thenReturn(expectedDto);

        AccountResponseDto result = accountService.getAccountById(accountId, ownerId);

        assertThat(result).isEqualTo(expectedDto);
    }

    @Test
    void getAccountById_shouldThrowEntityNotFoundException_whenNotFound() {
        when(accountRepository.findByIdAndOwnerUserId(accountId, ownerId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.getAccountById(accountId, ownerId))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining(accountId.toString())
                .hasMessageContaining(ownerId.toString());
    }

    @Test
    void topUp_shouldProcessNewTransactionAndUpdateBalance_whenValidRequest() {
        TopUpRequestDto requestDto = new TopUpRequestDto("50.25"); // 5025 minor
        UUID txId = UUID.randomUUID();

        LedgerTransaction tx = new LedgerTransaction();
        tx.setId(txId);
        tx.setStatus(LedgerTransactionStatus.COMPLETED);

        when(accountRepository.findByIdAndOwnerUserId(accountId, ownerId)).thenReturn(Optional.of(activeAccount));
        when(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(ownerId, idempotencyKey))
                .thenReturn(Optional.empty());
        when(systemAccountMetadataProvider.getByCurrency(Currency.RUB))
                .thenReturn(SystemAccountMetadata.from(systemAccount));
        when(accountBalanceRepository.findById(systemAccount.getId())).thenReturn(Optional.of(systemBalance));
        when(ledgerTransactionService.createAndSaveLedgerTransactionAndEntries(
                any(),
                eq(LedgerTransactionOperationType.TOP_UP),
                eq(LedgerAccountRef.from(systemAccount)),
                eq(LedgerAccountRef.from(activeAccount)),
                eq(5025L)
        )).thenReturn(tx);

        TopUpResponseDto response;
        TraceContext.putTraceId("top-up-trace-id");
        TraceContext.putSpanId("top-up-span-id");
        try {
            response = accountService.topUp(accountId, ownerId, requestDto, idempotencyKey);
        } finally {
            TraceContext.clear();
        }

        assertThat(response.transactionId()).isEqualTo(txId);
        assertThat(response.accountId()).isEqualTo(accountId);
        assertThat(response.amount()).isEqualTo("50.25");
        assertThat(response.currency()).isEqualTo("RUB");
        assertThat(response.status()).isEqualTo(LedgerTransactionStatus.COMPLETED.name());

        assertThat(balance.getBalanceMinor()).isEqualTo(15_025L);
        assertThat(balance.getUpdatedAt()).isNotNull();
        assertThat(systemBalance.getBalanceMinor()).isEqualTo(1_000_000L - 5025L);
        verify(accountBalanceRepository).saveAll(anyList());

        ArgumentCaptor<OutboxEvent> outboxCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(outboxCaptor.capture());
        OutboxEvent savedOutbox = outboxCaptor.getValue();
        assertThat(savedOutbox.getAggregateType()).isEqualTo("ACCOUNT");
        assertThat(savedOutbox.getAggregateId()).isEqualTo(accountId.toString());
        assertThat(savedOutbox.getEventType()).isEqualTo("TOP_UP");
        assertThat(savedOutbox.getTraceId()).isEqualTo("top-up-trace-id");
        assertThat(savedOutbox.getSpanId()).isEqualTo("top-up-span-id");
        assertThat(savedOutbox.isProcessed()).isFalse();

        ArgumentCaptor<IdempotencyRecord> idemCaptor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        verify(idempotencyRecordRepository).save(idemCaptor.capture());
        assertThat(idemCaptor.getValue().getUserId()).isEqualTo(ownerId);
        assertThat(idemCaptor.getValue().getIdempotencyKey()).isEqualTo(idempotencyKey);
    }

    @Test
    void topUp_shouldReturnExistingResponseWithoutDuplicateWrite_whenIdempotentRetryWithSameHash() {
        TopUpRequestDto requestDto = new TopUpRequestDto("50.25");
        String expectedHash = sha256(accountId + ":5025:RUB");

        LedgerTransaction existingTx = new LedgerTransaction();
        existingTx.setId(UUID.randomUUID());
        existingTx.setStatus(LedgerTransactionStatus.COMPLETED);

        IdempotencyRecord existingRecord = IdempotencyRecord.builder()
                .userId(ownerId)
                .idempotencyKey(idempotencyKey)
                .requestHash(expectedHash)
                .transaction(existingTx)
                .build();

        when(accountRepository.findByIdAndOwnerUserId(accountId, ownerId)).thenReturn(Optional.of(activeAccount));
        when(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(ownerId, idempotencyKey))
                .thenReturn(Optional.of(existingRecord));

        TopUpResponseDto response = accountService.topUp(accountId, ownerId, requestDto, idempotencyKey);

        assertThat(response.transactionId()).isEqualTo(existingTx.getId());
        assertThat(response.amount()).isEqualTo("50.25");
        assertThat(balance.getBalanceMinor()).isEqualTo(10_000L);

        verify(ledgerTransactionService, never()).createAndSaveLedgerTransactionAndEntries(any(), any(), any(), any(), anyLong());
        verify(accountBalanceRepository, never()).saveAll(anyList());
        verify(outboxEventRepository, never()).save(any());
        verify(idempotencyRecordRepository, never()).save(any());
    }

    @Test
    void topUp_shouldThrowMissMatchIdempotencyKeyException_whenSameKeyWithDifferentPayload() {
        TopUpRequestDto requestDto = new TopUpRequestDto("99.00");
        IdempotencyRecord existingRecord = IdempotencyRecord.builder()
                .userId(ownerId)
                .idempotencyKey(idempotencyKey)
                .requestHash(sha256(accountId + ":5025:RUB"))
                .build();

        when(accountRepository.findByIdAndOwnerUserId(accountId, ownerId)).thenReturn(Optional.of(activeAccount));
        when(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(ownerId, idempotencyKey))
                .thenReturn(Optional.of(existingRecord));

        assertThatThrownBy(() -> accountService.topUp(accountId, ownerId, requestDto, idempotencyKey))
                .isInstanceOf(MissMatchIdempotencyKeyException.class);

        verify(ledgerTransactionService, never()).createAndSaveLedgerTransactionAndEntries(any(), any(), any(), any(), anyLong());
        verify(accountBalanceRepository, never()).saveAll(anyList());
    }

    @Test
    void topUp_shouldThrowIllegalArgumentException_whenAmountIsZeroOrNegative() {
        TopUpRequestDto zeroDto = new TopUpRequestDto("0.00");
        TopUpRequestDto negativeDto = new TopUpRequestDto("-10.00");

        assertThatThrownBy(() -> accountService.topUp(accountId, ownerId, zeroDto, idempotencyKey))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> accountService.topUp(accountId, ownerId, negativeDto, idempotencyKey))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(accountRepository, idempotencyRecordRepository, ledgerTransactionService);
    }

    @Test
    void topUp_shouldThrowNumberFormatException_whenAmountIsNotNumber() {
        TopUpRequestDto invalidDto = new TopUpRequestDto("abc");

        assertThatThrownBy(() -> accountService.topUp(accountId, ownerId, invalidDto, idempotencyKey))
                .isInstanceOf(NumberFormatException.class);
    }

    @Test
    void topUp_shouldThrowEntityNotFoundException_whenAccountMissing() {
        TopUpRequestDto requestDto = new TopUpRequestDto("10.00");
        when(accountRepository.findByIdAndOwnerUserId(accountId, ownerId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.topUp(accountId, ownerId, requestDto, idempotencyKey))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void topUp_shouldThrowIllegalStateException_whenAccountNotActive() {
        activeAccount.setStatus(AccountStatus.BLOCKED);
        TopUpRequestDto requestDto = new TopUpRequestDto("10.00");
        when(accountRepository.findByIdAndOwnerUserId(accountId, ownerId)).thenReturn(Optional.of(activeAccount));

        assertThatThrownBy(() -> accountService.topUp(accountId, ownerId, requestDto, idempotencyKey))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("is not active");
    }

    @Test
    void topUp_shouldThrowEntityNotFoundException_whenSystemAccountMissing() {
        TopUpRequestDto requestDto = new TopUpRequestDto("10.00");
        when(accountRepository.findByIdAndOwnerUserId(accountId, ownerId)).thenReturn(Optional.of(activeAccount));
        when(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(ownerId, idempotencyKey))
                .thenReturn(Optional.empty());
        when(systemAccountMetadataProvider.getByCurrency(Currency.RUB))
                .thenThrow(new EntityNotFoundException("System account with currency: RUB not found"));

        assertThatThrownBy(() -> accountService.topUp(accountId, ownerId, requestDto, idempotencyKey))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("System account");
    }

    @Test
    void topUp_shouldThrowEntityNotFoundException_whenSystemBalanceMissing() {
        TopUpRequestDto requestDto = new TopUpRequestDto("10.00");

        when(accountRepository.findByIdAndOwnerUserId(accountId, ownerId)).thenReturn(Optional.of(activeAccount));
        when(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(ownerId, idempotencyKey))
                .thenReturn(Optional.empty());
        when(systemAccountMetadataProvider.getByCurrency(Currency.RUB))
                .thenReturn(SystemAccountMetadata.from(systemAccount));
        when(accountBalanceRepository.findById(systemAccount.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.topUp(accountId, ownerId, requestDto, idempotencyKey))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("System account");

        verify(ledgerTransactionService, never())
                .createAndSaveLedgerTransactionAndEntries(any(), any(), any(), any(), anyLong());
    }

    @Test
    void topUp_shouldThrowArithmeticException_whenBalanceOverflowOccurs() {
        TopUpRequestDto requestDto = new TopUpRequestDto("50.25");
        balance.setBalanceMinor(Long.MAX_VALUE - 10L);

        LedgerTransaction tx = new LedgerTransaction();
        tx.setId(UUID.randomUUID());
        tx.setStatus(LedgerTransactionStatus.COMPLETED);

        when(accountRepository.findByIdAndOwnerUserId(accountId, ownerId)).thenReturn(Optional.of(activeAccount));
        when(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(ownerId, idempotencyKey))
                .thenReturn(Optional.empty());
        when(systemAccountMetadataProvider.getByCurrency(Currency.RUB))
                .thenReturn(SystemAccountMetadata.from(systemAccount));
        when(accountBalanceRepository.findById(systemAccount.getId())).thenReturn(Optional.of(systemBalance));
        when(ledgerTransactionService.createAndSaveLedgerTransactionAndEntries(
                any(),
                eq(LedgerTransactionOperationType.TOP_UP),
                eq(LedgerAccountRef.from(systemAccount)),
                eq(LedgerAccountRef.from(activeAccount)),
                eq(5025L)
        )).thenReturn(tx);

        assertThatThrownBy(() -> accountService.topUp(accountId, ownerId, requestDto, idempotencyKey))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    void getSummaryBalance_shouldConvertAndTruncateDownToTwoDecimals() {
        Account accRub = new Account();
        accRub.setId(UUID.randomUUID());
        Account accUsd = new Account();
        accUsd.setId(UUID.randomUUID());

        AccountResponseDto dtoRub = new AccountResponseDto(
                accRub.getId(), Currency.RUB, new BigDecimal("100.00"), AccountStatus.ACTIVE, LocalDateTime.now()
        );
        AccountResponseDto dtoUsd = new AccountResponseDto(
                accUsd.getId(), Currency.USD, new BigDecimal("10.00"), AccountStatus.ACTIVE, LocalDateTime.now()
        );

        LocalDateTime ratesUpdatedAt = LocalDateTime.of(2026, 11, 29, 12, 0);

        when(accountRepository.findByOwnerUserId(ownerId)).thenReturn(List.of(accRub, accUsd));
        when(mapper.toDto(accRub)).thenReturn(dtoRub);
        when(mapper.toDto(accUsd)).thenReturn(dtoUsd);
        when(exchangeRateService.getExchangeRate(Currency.RUB, Currency.EUR)).thenReturn(new BigDecimal("0.01"));
        when(exchangeRateService.getExchangeRate(Currency.USD, Currency.EUR)).thenReturn(new BigDecimal("0.92345"));
        when(exchangeRateService.getLastUpdated()).thenReturn(ratesUpdatedAt);

        SummaryBalancesDto summary = accountService.getSummaryBalance(ownerId, Currency.EUR);

        assertThat(summary.currency()).isEqualTo(Currency.EUR);
        assertThat(summary.balance()).isEqualByComparingTo("10.23");
        assertThat(summary.lastUpdate()).isEqualTo(ratesUpdatedAt);
    }

    @Test
    void getSummaryBalance_shouldReturnZero_whenUserHasNoAccounts() {
        LocalDateTime ratesUpdatedAt = LocalDateTime.now();
        when(accountRepository.findByOwnerUserId(ownerId)).thenReturn(List.of());
        when(exchangeRateService.getLastUpdated()).thenReturn(ratesUpdatedAt);

        SummaryBalancesDto summary = accountService.getSummaryBalance(ownerId, Currency.USD);

        assertThat(summary.currency()).isEqualTo(Currency.USD);
        assertThat(summary.balance()).isEqualByComparingTo("0.00");
        assertThat(summary.lastUpdate()).isEqualTo(ratesUpdatedAt);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}

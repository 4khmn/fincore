package com.fincore.schedulerservice.integration;

import com.fincore.schedulerservice.client.LedgerGrpcClient;
import com.fincore.schedulerservice.dto.ScheduleCreateDto;
import com.fincore.schedulerservice.entity.ScheduledOperation;
import com.fincore.schedulerservice.entity.enums.ScheduleStatus;
import com.fincore.schedulerservice.entity.enums.ScheduleType;
import com.fincore.schedulerservice.repository.ScheduledOperationRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
class ScheduleControllerIntegrationTest extends BaseIT {

    private static final UUID OWNER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID SCHEDULE_ID_ONCE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SCHEDULE_ID_RECURRING = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID FROM_ACCOUNT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID TO_ACCOUNT_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ScheduledOperationRepository operationRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private LedgerGrpcClient ledgerGrpcClient;

    // ==================== GET /api/v1/schedules/{id} ====================

    @Test
    @Sql(scripts = "classpath:sql/scheduler/init_schedules.sql", executionPhase = org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    void getScheduleById_ONCE_ReturnsSchedule() throws Exception {
        mockMvc.perform(get("/api/v1/schedules/{scheduleId}", SCHEDULE_ID_ONCE)
                        .with(jwt().jwt(token -> token.subject(OWNER_ID.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(SCHEDULE_ID_ONCE.toString()))
                .andExpect(jsonPath("$.scheduleType").value("ONCE"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.amount").value(100.00))
                .andExpect(jsonPath("$.currency").value("RUB"))
                .andExpect(jsonPath("$.fromAccountId").value(FROM_ACCOUNT_ID.toString()))
                .andExpect(jsonPath("$.toAccountId").value(TO_ACCOUNT_ID.toString()))
                .andExpect(jsonPath("$.cronExpression").isEmpty())
                .andExpect(jsonPath("$.timeZone").value("UTC"));

        // Проверяем в БД напрямую (как в референсе transfer-service)
        ScheduledOperation op = operationRepository.findById(SCHEDULE_ID_ONCE).orElseThrow();
        assertThat(op.getOwnerUserId()).isEqualTo(OWNER_ID);
        assertThat(op.getScheduleType()).isEqualTo(ScheduleType.ONCE);
    }

    @Test
    @Sql(scripts = "classpath:sql/scheduler/init_schedules.sql", executionPhase = org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    void getScheduleById_RECURRING_ReturnsScheduleWithCronAndTimezone() throws Exception {
        mockMvc.perform(get("/api/v1/schedules/{scheduleId}", SCHEDULE_ID_RECURRING)
                        .with(jwt().jwt(token -> token.subject(OWNER_ID.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(SCHEDULE_ID_RECURRING.toString()))
                .andExpect(jsonPath("$.scheduleType").value("RECURRING"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.amount").value(100.00))
                .andExpect(jsonPath("$.currency").value("RUB"))
                .andExpect(jsonPath("$.cronExpression").value("0 0 12 * * ?"))
                .andExpect(jsonPath("$.timeZone").value("Europe/Moscow"));

        ScheduledOperation op = operationRepository.findById(SCHEDULE_ID_RECURRING).orElseThrow();
        assertThat(op.getScheduleType()).isEqualTo(ScheduleType.RECURRING);
        assertThat(op.getCronExpression()).isEqualTo("0 0 12 * * ?");
        assertThat(op.getTimeZone()).isEqualTo("Europe/Moscow");
        assertThat(op.getExecuteAt()).isNull();
    }

    @Test
    @Sql(scripts = "classpath:sql/scheduler/init_schedules.sql", executionPhase = org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    void getScheduleById_WrongOwner_Returns404() throws Exception {
        UUID otherOwner = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/schedules/{scheduleId}", SCHEDULE_ID_ONCE)
                        .with(jwt().jwt(token -> token.subject(otherOwner.toString()))))
                .andExpect(status().isNotFound());
    }

    @Test
    @Sql(scripts = "classpath:sql/scheduler/init_schedules.sql", executionPhase = org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    void getScheduleById_NotFound_Returns404() throws Exception {
        mockMvc.perform(get("/api/v1/schedules/{scheduleId}", UUID.randomUUID())
                        .with(jwt().jwt(token -> token.subject(OWNER_ID.toString()))))
                .andExpect(status().isNotFound());
    }

    // ==================== POST /api/v1/schedules ====================

    @Test
    void createSchedule_ONCE_ReturnsCreatedAndSaved() throws Exception {
        doNothing().when(ledgerGrpcClient).checkAccounts(any(), any(), any(), any());

        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.ONCE.name(), "RUB",
                OffsetDateTime.parse("2026-12-14T12:00:00+03:00"), null, null
        );

        long countBefore = operationRepository.count();

        mockMvc.perform(post("/api/v1/schedules")
                        .with(jwt().jwt(token -> token.subject(OWNER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scheduleType").value("ONCE"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.amount").value(100.00))
                .andExpect(jsonPath("$.currency").value("RUB"));

        // Проверяем, что в БД добавилась запись
        await().atMost(5, TimeUnit.SECONDS)
                .untilAsserted(() -> assertThat(operationRepository.count()).isEqualTo(countBefore + 1));
    }

    @Test
    void createSchedule_RECURRING_ReturnsCreatedAndSaved() throws Exception {
        doNothing().when(ledgerGrpcClient).checkAccounts(any(), any(), any(), any());

        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.RECURRING.name(), "RUB",
                null, "0 0 12 * * ?", "Europe/Moscow"
        );

        long countBefore = operationRepository.count();

        mockMvc.perform(post("/api/v1/schedules")
                        .with(jwt().jwt(token -> token.subject(OWNER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scheduleType").value("RECURRING"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        await().atMost(5, TimeUnit.SECONDS)
                .untilAsserted(() -> assertThat(operationRepository.count()).isEqualTo(countBefore + 1));

        ScheduledOperation recurring = operationRepository.findAll().stream()
                .filter(o -> o.getScheduleType() == ScheduleType.RECURRING)
                .findFirst()
                .orElseThrow();
        assertThat(recurring.getCronExpression()).isEqualTo("0 0 12 * * ?");
        assertThat(recurring.getTimeZone()).isEqualTo("Europe/Moscow");
    }

    @Test
    void createSchedule_TransferToSelf_Returns400() throws Exception {
        doNothing().when(ledgerGrpcClient).checkAccounts(any(), any(), any(), any());

        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, FROM_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.ONCE.name(), "RUB",
                OffsetDateTime.parse("2026-12-14T12:00:00+03:00"), null, null
        );

        long countBefore = operationRepository.count();

        mockMvc.perform(post("/api/v1/schedules")
                        .with(jwt().jwt(token -> token.subject(OWNER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Cannot transfer to the same account"));

        assertThat(operationRepository.count()).isEqualTo(countBefore);
    }

    @Test
    void createSchedule_AmountZero_Returns400() throws Exception {
        doNothing().when(ledgerGrpcClient).checkAccounts(any(), any(), any(), any());

        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.ZERO,
                ScheduleType.ONCE.name(), "RUB",
                OffsetDateTime.parse("2026-12-14T12:00:00+03:00"), null, null
        );

        long countBefore = operationRepository.count();

        mockMvc.perform(post("/api/v1/schedules")
                        .with(jwt().jwt(token -> token.subject(OWNER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("amount: must be greater than or equal to 0.01"));

        assertThat(operationRepository.count()).isEqualTo(countBefore);
    }

    @Test
    void createSchedule_LedgerClientThrowsDifferentCurrencies_Returns500AndNothingSaved() throws Exception {
        doThrowNewRuntimeException("Accounts have different currencies");

        ScheduleCreateDto dto = new ScheduleCreateDto(
                FROM_ACCOUNT_ID, TO_ACCOUNT_ID, BigDecimal.valueOf(100.00),
                ScheduleType.ONCE.name(), "RUB",
                OffsetDateTime.parse("2026-12-14T12:00:00+03:00"), null, null
        );

        long countBefore = operationRepository.count();

        mockMvc.perform(post("/api/v1/schedules")
                        .with(jwt().jwt(token -> token.subject(OWNER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isInternalServerError());

        assertThat(operationRepository.count()).isEqualTo(countBefore);
    }

    private void doThrowNewRuntimeException(String message) {
        org.mockito.Mockito.doThrow(new RuntimeException(message))
                .when(ledgerGrpcClient).checkAccounts(any(), any(), any(), any());
    }
}

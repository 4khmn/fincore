package com.fincore.schedulerservice.dto;

import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;

public record ScheduleUpdateDto(
        @DecimalMin(value = "0.01", inclusive = true) BigDecimal amount
) {
}

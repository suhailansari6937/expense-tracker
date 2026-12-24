package com.dev.expense.tracker.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import lombok.Data;

@Data
public class BudgetRequestDTO {

    @NotNull(message = "Amount is required")
    @ValidAmount
    private BigDecimal amount;

    @NotNull(message = "Month is required")
    @Min(1) @Max(12)
    private Integer month;

    @NotNull(message = "Year is required")
    @Min(1) @Max(9999)
    private Integer year;
}
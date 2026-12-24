package com.dev.expense.tracker.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class BudgetUpdateDTO {

    @NotNull(message = "Amount is required")
    @ValidAmount
    private BigDecimal amount;
}
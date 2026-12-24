package com.dev.expense.tracker.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import lombok.Data;

import java.time.LocalDate;

@Data
public class ExpenseRequestDTO {
    @NotBlank(message = "Title is required")
    @Size(max = 150)
    private String title;

    @NotNull(message = "Amount is required")
    @ValidAmount
    private BigDecimal amount;

    @NotBlank(message = "Category is required")
    @Size(max = 100)
    private String category;

    @NotNull(message = "Expense date is required")
    private LocalDate expenseDate;


}

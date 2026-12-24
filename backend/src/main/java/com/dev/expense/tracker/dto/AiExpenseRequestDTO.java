package com.dev.expense.tracker.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AiExpenseRequestDTO(@NotBlank @Size(max = 500) String text) {}

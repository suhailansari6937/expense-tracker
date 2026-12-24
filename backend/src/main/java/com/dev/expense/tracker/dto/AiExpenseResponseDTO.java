package com.dev.expense.tracker.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// A review-only draft. Null fields need clarification before manual entry.
public record AiExpenseResponseDTO(BigDecimal amount, String description, String category, LocalDate expenseDate,
                                   boolean requiresConfirmation, List<String> clarifications) {}
